/*
  EXPERIMENTAL, DESTRUCTIVE WRITE CAPABILITY: synthetic/test database only.
  Requires reviewed 001 contract and Atiran-compatible prefactor schema.
  Does not create logins, configure bindings, or grant permissions.
  Do not install in production without DBA/security review, load testing, backup,
  migration/rollback plan, exact Atiran workflow validation, and UI review.
  Formal invoicing remains a manual operation in Atiran.
*/
SET XACT_ABORT ON;
GO
IF OBJECT_ID(N'meelano_sales_manager.assert_access', N'P') IS NULL
    THROW 51100, 'Read access contract is required.', 1;
IF OBJECT_ID(N'dbo.meelano_prefactors', N'U') IS NULL OR OBJECT_ID(N'dbo.meelano_prefactor_items', N'U') IS NULL
    THROW 51101, 'Prefactor tables are required.', 1;
IF COL_LENGTH('dbo.meelano_prefactors', 'ready_for_invoice') IS NULL
   OR COL_LENGTH('dbo.meelano_prefactors', 'updated_at') IS NULL
    THROW 51102, 'Required decision columns are missing.', 1;
GO
IF OBJECT_ID(N'meelano_sales_manager.decision_audit', N'U') IS NULL
CREATE TABLE meelano_sales_manager.decision_audit (
    request_id uniqueidentifier NOT NULL PRIMARY KEY,
    prefactor_id bigint NOT NULL,
    actor_user_id int NOT NULL,
    actor_login_sid varbinary(85) NOT NULL,
    old_status nvarchar(30) NOT NULL,
    new_status nvarchar(30) NOT NULL,
    note nvarchar(700) NOT NULL,
    reviewed_hash binary(32) NOT NULL,
    recorded_at_utc datetime2 NOT NULL CONSTRAINT DF_msm_decision_audit_time DEFAULT SYSUTCDATETIME()
);
GO
/* Additional opt-in for isolated test copies, NOT proof that a database is a backup.
   A privileged DBA must explicitly enable it in a reviewed disposable environment.
   The application login must never be able to modify this table. */
IF OBJECT_ID(N'meelano_sales_manager.test_write_policy', N'U') IS NULL
BEGIN
    CREATE TABLE meelano_sales_manager.test_write_policy (
        singleton_id tinyint NOT NULL CONSTRAINT PK_msm_test_write_policy PRIMARY KEY
            CONSTRAINT CK_msm_test_write_singleton CHECK (singleton_id = 1),
        enabled bit NOT NULL CONSTRAINT DF_msm_test_write_disabled DEFAULT (0)
    );
    INSERT meelano_sales_manager.test_write_policy(singleton_id, enabled) VALUES (1, 0);
END;
GO
/* Internal helper; never grant EXECUTE directly. The caller owns the transaction. */
CREATE OR ALTER PROCEDURE meelano_sales_manager.snapshot_prefactor_internal
    @prefactor_id bigint,
    @header xml OUTPUT,
    @items xml OUTPUT,
    @fingerprint varbinary(32) OUTPUT
WITH EXECUTE AS OWNER
AS
BEGIN
    SET NOCOUNT ON;
    IF @@TRANCOUNT = 0 THROW 51103, 'A transaction is required.', 1;
    EXEC meelano_sales_manager.assert_access;
    IF @prefactor_id IS NULL OR @prefactor_id <= 0 THROW 51104, 'Invalid prefactor id.', 1;
    IF NOT EXISTS (SELECT 1 FROM dbo.meelano_prefactors WITH (HOLDLOCK) WHERE id = @prefactor_id)
        THROW 51105, 'Prefactor does not exist.', 1;
    SELECT @header = (SELECT p.* FROM dbo.meelano_prefactors p WITH (HOLDLOCK)
                      WHERE p.id = @prefactor_id FOR XML RAW('header'), ELEMENTS XSINIL, TYPE);
    SELECT @items = (SELECT i.* FROM dbo.meelano_prefactor_items i WITH (HOLDLOCK)
                     WHERE i.prefactor_id = @prefactor_id ORDER BY i.id
                     FOR XML RAW('item'), ROOT('items'), ELEMENTS XSINIL, TYPE);
    SET @fingerprint = HASHBYTES('SHA2_256', CONVERT(varbinary(max),
        CONVERT(nvarchar(max), @header) + N'|' + CONVERT(nvarchar(max), @items)));
    IF @fingerprint IS NULL OR DATALENGTH(@fingerprint) <> 32 THROW 51106, 'Snapshot unavailable.', 1;
END;
GO
/* Caller must review the returned header AND all item data before deciding. */
CREATE OR ALTER PROCEDURE meelano_sales_manager.review_prefactor_draft @prefactor_id bigint
WITH EXECUTE AS OWNER
AS
BEGIN
    SET NOCOUNT ON;
    SET XACT_ABORT ON;
    SET TRANSACTION ISOLATION LEVEL SERIALIZABLE;
    BEGIN TRY
        BEGIN TRANSACTION;
        EXEC meelano_sales_manager.assert_access;
        DECLARE @header xml, @items xml, @hash varbinary(32);
        EXEC meelano_sales_manager.snapshot_prefactor_internal @prefactor_id, @header OUTPUT, @items OUTPUT, @hash OUTPUT;
        /* Return text instead of the XML TDS type for compatibility with older JDBC drivers.
           Never truncate a review: oversized snapshots must be handled through another workflow. */
        IF DATALENGTH(CONVERT(nvarchar(max), @header)) > 2097152
           OR DATALENGTH(CONVERT(nvarchar(max), @items)) > 2097152
            THROW 51115, 'Review snapshot exceeds the supported size.', 1;
        SELECT @hash AS reviewed_hash, CONVERT(nvarchar(max), @header) AS header_xml,
               CONVERT(nvarchar(max), @items) AS items_xml;
        COMMIT TRANSACTION;
    END TRY
    BEGIN CATCH
        IF XACT_STATE() <> 0 ROLLBACK TRANSACTION;
        THROW;
    END CATCH;
END;
GO
/* Status change only; never creates an invoice. No automatic permissions. */
CREATE OR ALTER PROCEDURE meelano_sales_manager.decide_prefactor_draft
    @request_id uniqueidentifier,
    @prefactor_id bigint,
    @reviewed_hash varbinary(32),
    @decision nvarchar(30),
    @note nvarchar(max)
WITH EXECUTE AS OWNER
AS
BEGIN
    SET NOCOUNT ON;
    SET XACT_ABORT ON;
    SET TRANSACTION ISOLATION LEVEL SERIALIZABLE;
    BEGIN TRY
        BEGIN TRANSACTION;
        EXEC meelano_sales_manager.assert_access;
        IF NOT EXISTS (SELECT 1 FROM meelano_sales_manager.test_write_policy WITH (HOLDLOCK)
                       WHERE singleton_id = 1 AND enabled = 1)
            THROW 51116, 'Experimental test writes are disabled.', 1;
        IF @request_id IS NULL OR @prefactor_id IS NULL OR @prefactor_id <= 0
           OR @reviewed_hash IS NULL OR DATALENGTH(@reviewed_hash) <> 32
            THROW 51107, 'Invalid decision request.', 1;
        IF @decision IS NULL OR DATALENGTH(@decision) <> DATALENGTH(RTRIM(@decision))
           OR @decision COLLATE Latin1_General_100_BIN2 NOT IN (N'approved', N'rejected', N'needs_revision')
            THROW 51108, 'Invalid decision.', 1;
        SET @note = COALESCE(@note, N'');
        /* SQL LTRIM/RTRIM only removes ordinary spaces. Reject notes made solely
           of Unicode whitespace even when a client bypasses the Java validation. */
        DECLARE @meaningful_note nvarchar(max) = @note, @whitespace_index int = 1;
        DECLARE @whitespace nvarchar(32) = NCHAR(9)+NCHAR(10)+NCHAR(11)+NCHAR(12)+NCHAR(13)
            +NCHAR(28)+NCHAR(29)+NCHAR(30)+NCHAR(31)+NCHAR(32)+NCHAR(133)+NCHAR(160)
            +NCHAR(5760)+NCHAR(8192)+NCHAR(8193)+NCHAR(8194)+NCHAR(8195)+NCHAR(8196)
            +NCHAR(8197)+NCHAR(8198)+NCHAR(8199)+NCHAR(8200)+NCHAR(8201)+NCHAR(8202)
            +NCHAR(8232)+NCHAR(8233)+NCHAR(8239)+NCHAR(8287)+NCHAR(12288);
        WHILE @whitespace_index <= DATALENGTH(@whitespace) / 2
        BEGIN
            SET @meaningful_note = REPLACE(@meaningful_note COLLATE Latin1_General_100_BIN2,
                SUBSTRING(@whitespace, @whitespace_index, 1) COLLATE Latin1_General_100_BIN2, N'');
            SET @whitespace_index += 1;
        END;
        IF DATALENGTH(@note) > 1400 OR (@decision <> N'approved' AND DATALENGTH(@meaningful_note) = 0)
            THROW 51109, 'A valid note is required.', 1;
        DECLARE @sid varbinary(85) = SUSER_SID(ORIGINAL_LOGIN()), @actor int;
        SELECT @actor = atiran_user_id FROM meelano_sales_manager.login_binding WITH (HOLDLOCK) WHERE login_sid = @sid AND enabled = 1;
        IF @actor IS NULL THROW 51110, 'Sales manager access denied.', 1;
        /* A repeated id is successful only for the same actor and identical payload. */
        IF EXISTS (SELECT 1 FROM meelano_sales_manager.decision_audit WITH (UPDLOCK, HOLDLOCK) WHERE request_id = @request_id)
        BEGIN
            IF NOT EXISTS (SELECT 1 FROM meelano_sales_manager.decision_audit WHERE request_id = @request_id
                AND prefactor_id = @prefactor_id AND actor_user_id = @actor AND actor_login_sid = @sid
                AND new_status COLLATE Latin1_General_100_BIN2 = @decision COLLATE Latin1_General_100_BIN2
                AND reviewed_hash = @reviewed_hash
                AND CONVERT(varbinary(max), note) = CONVERT(varbinary(max), @note))
                THROW 51111, 'Request id already used with another payload.', 1;
            COMMIT TRANSACTION;
            SELECT CAST(1 AS bit) AS already_applied;
            RETURN;
        END;
        DECLARE @header xml, @items xml, @actual_hash varbinary(32), @old_status nvarchar(30);
        EXEC meelano_sales_manager.snapshot_prefactor_internal @prefactor_id, @header OUTPUT, @items OUTPUT, @actual_hash OUTPUT;
        IF @actual_hash <> @reviewed_hash THROW 51112, 'Prefactor changed since review.', 1;
        SELECT @old_status = status FROM dbo.meelano_prefactors WITH (UPDLOCK, HOLDLOCK) WHERE id = @prefactor_id;
        IF @old_status IS NULL OR @old_status COLLATE Latin1_General_100_BIN2 NOT IN (N'pending_approval', N'needs_revision')
            THROW 51113, 'Prefactor is not awaiting a decision.', 1;
        UPDATE dbo.meelano_prefactors
            SET status = @decision, approval_reason = CONVERT(nvarchar(700), @note),
                ready_for_invoice = CASE WHEN @decision = N'approved' THEN 1 ELSE 0 END,
                updated_at = SYSDATETIME()
            WHERE id = @prefactor_id;
        IF @@ROWCOUNT <> 1 THROW 51114, 'Prefactor update failed.', 1;
        INSERT meelano_sales_manager.decision_audit(request_id,prefactor_id,actor_user_id,actor_login_sid,old_status,new_status,note,reviewed_hash)
            VALUES (@request_id,@prefactor_id,@actor,@sid,@old_status,@decision,CONVERT(nvarchar(700), @note),@reviewed_hash);
        COMMIT TRANSACTION;
        SELECT CAST(0 AS bit) AS already_applied;
    END TRY
    BEGIN CATCH
        IF XACT_STATE() <> 0 ROLLBACK TRANSACTION;
        THROW;
    END CATCH;
END;
GO
/* Diagnostic for recovering the outcome of an identical request. A zero result means
   only that no matching committed audit entry existed at this check; it does NOT prove
   another attempt cannot commit later. Retry only with the same request and payload. */
CREATE OR ALTER PROCEDURE meelano_sales_manager.check_decision_request_draft
    @request_id uniqueidentifier,
    @prefactor_id bigint,
    @reviewed_hash varbinary(32),
    @decision nvarchar(30),
    @note nvarchar(max)
WITH EXECUTE AS OWNER
AS
BEGIN
    SET NOCOUNT ON;
    SET XACT_ABORT ON;
    SET TRANSACTION ISOLATION LEVEL SERIALIZABLE;
    BEGIN TRY
        BEGIN TRANSACTION;
        EXEC meelano_sales_manager.assert_access;
        IF @request_id IS NULL OR @prefactor_id IS NULL OR @prefactor_id <= 0
           OR @reviewed_hash IS NULL OR DATALENGTH(@reviewed_hash) <> 32
            THROW 51107, 'Invalid decision request.', 1;
        IF @decision IS NULL OR DATALENGTH(@decision) <> DATALENGTH(RTRIM(@decision))
           OR @decision COLLATE Latin1_General_100_BIN2 NOT IN (N'approved', N'rejected', N'needs_revision')
            THROW 51108, 'Invalid decision.', 1;
        SET @note = COALESCE(@note, N'');
        IF DATALENGTH(@note) > 1400 THROW 51109, 'A valid note is required.', 1;
        DECLARE @sid varbinary(85) = SUSER_SID(ORIGINAL_LOGIN()), @actor int, @applied bit = 0;
        SELECT @actor = atiran_user_id FROM meelano_sales_manager.login_binding WITH (HOLDLOCK)
            WHERE login_sid = @sid AND enabled = 1;
        IF @actor IS NULL THROW 51110, 'Sales manager access denied.', 1;
        IF EXISTS (SELECT 1 FROM meelano_sales_manager.decision_audit WITH (HOLDLOCK) WHERE request_id = @request_id)
        BEGIN
            IF NOT EXISTS (SELECT 1 FROM meelano_sales_manager.decision_audit WHERE request_id = @request_id
                AND prefactor_id = @prefactor_id AND actor_user_id = @actor AND actor_login_sid = @sid
                AND new_status COLLATE Latin1_General_100_BIN2 = @decision COLLATE Latin1_General_100_BIN2
                AND reviewed_hash = @reviewed_hash
                AND CONVERT(varbinary(max), note) = CONVERT(varbinary(max), @note))
                THROW 51111, 'Request id already used with another payload.', 1;
            SET @applied = 1;
        END;
        COMMIT TRANSACTION;
        SELECT @applied AS applied;
    END TRY
    BEGIN CATCH
        IF XACT_STATE() <> 0 ROLLBACK TRANSACTION;
        THROW;
    END CATCH;
END;
GO
/* No GRANTs, no account changes and no invoice creation. */
