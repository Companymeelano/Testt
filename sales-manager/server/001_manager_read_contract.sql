/*
  EXPERIMENTAL - install manually on an isolated copy only, never on production yet.
  Requires dbo.sys_users and dbo.Roles from the verified Atiran installation, and
  the visitor prefactor tables. No login, binding or EXECUTE permission is created.

  The DBA must bind EACH manager to a unique SQL Server login SID and explicitly
  configure the exact Atiran role id. The login must not be shared, privileged,
  impersonable by untrusted users, or able to access business tables directly.
  ORIGINAL_LOGIN identifies the SQL login, not an Atiran password authentication.
  A VPN / authenticated encryption is still required for the connection.
*/
SET XACT_ABORT ON;
GO
IF OBJECT_ID(N'dbo.sys_users', N'U') IS NULL OR OBJECT_ID(N'dbo.Roles', N'U') IS NULL
    THROW 51000, 'Required Atiran role tables are missing.', 1;
IF OBJECT_ID(N'dbo.meelano_prefactors', N'U') IS NULL OR OBJECT_ID(N'dbo.meelano_prefactor_items', N'U') IS NULL
    THROW 51001, 'Required visitor prefactor tables are missing.', 1;
GO
IF SCHEMA_ID(N'meelano_sales_manager') IS NULL EXEC(N'CREATE SCHEMA meelano_sales_manager AUTHORIZATION dbo');
GO
IF OBJECT_ID(N'meelano_sales_manager.allowed_role', N'U') IS NULL
CREATE TABLE meelano_sales_manager.allowed_role (
    role_id int NOT NULL PRIMARY KEY,
    enabled bit NOT NULL CONSTRAINT DF_msm_role_enabled DEFAULT (0),
    CONSTRAINT FK_msm_allowed_role FOREIGN KEY (role_id) REFERENCES dbo.Roles(id)
);
GO
IF OBJECT_ID(N'meelano_sales_manager.login_binding', N'U') IS NULL
CREATE TABLE meelano_sales_manager.login_binding (
    login_sid varbinary(85) NOT NULL PRIMARY KEY,
    atiran_user_id int NOT NULL UNIQUE,
    enabled bit NOT NULL CONSTRAINT DF_msm_binding_enabled DEFAULT (0),
    CONSTRAINT FK_msm_binding_user FOREIGN KEY (atiran_user_id) REFERENCES dbo.sys_users(user_id)
);
GO
/* Only a DBA may manage the two tables. All decisions fail closed. */
CREATE OR ALTER PROCEDURE meelano_sales_manager.assert_access
WITH EXECUTE AS OWNER
AS
BEGIN
    SET NOCOUNT ON;
    DECLARE @sid varbinary(85) = SUSER_SID(ORIGINAL_LOGIN());
    IF @sid IS NULL OR NOT EXISTS (
        SELECT 1
        FROM meelano_sales_manager.login_binding b
        JOIN dbo.sys_users u ON u.user_id = b.atiran_user_id
        JOIN meelano_sales_manager.allowed_role r ON r.role_id = u.role_id
        JOIN dbo.Roles actual_role ON actual_role.id = r.role_id
        WHERE b.login_sid = @sid AND b.enabled = 1 AND r.enabled = 1
          AND u.active = 1 AND u.IsLocked = 0
    ) THROW 51002, 'Sales manager access denied.', 1;
END;
GO
/* Diagnostic only: no business data, no Atiran-password authentication, no GRANT. */
CREATE OR ALTER PROCEDURE meelano_sales_manager.check_access
WITH EXECUTE AS OWNER
AS
BEGIN
    SET NOCOUNT ON;
    EXEC meelano_sales_manager.assert_access;
    SELECT CAST(1 AS int) AS contract_version;
END;
GO
/* TOP limit is explicit; no implicit claim that this is the entire dataset. */
CREATE OR ALTER PROCEDURE meelano_sales_manager.list_prefactors
WITH EXECUTE AS OWNER
AS
BEGIN
    SET NOCOUNT ON;
    EXEC meelano_sales_manager.assert_access;
    SELECT TOP (200) p.id, p.visitor_username, p.visitor_id,
           p.customer_name, p.customer_code, p.grand_total, p.status,
           p.created_at, p.approval_reason, COUNT_BIG(i.id) AS item_count
    FROM dbo.meelano_prefactors p
    LEFT JOIN dbo.meelano_prefactor_items i ON i.prefactor_id = p.id
    GROUP BY p.id, p.visitor_username, p.visitor_id, p.customer_name,
             p.customer_code, p.grand_total, p.status, p.created_at, p.approval_reason
    ORDER BY p.id DESC;
END;
GO
/* Keyset pagination; each call rechecks access, without granting additional permissions. */
CREATE OR ALTER PROCEDURE meelano_sales_manager.list_prefactors_before @before_id bigint
WITH EXECUTE AS OWNER
AS
BEGIN
    SET NOCOUNT ON;
    EXEC meelano_sales_manager.assert_access;
    IF @before_id IS NULL OR @before_id <= 0 THROW 51004, 'Invalid page cursor.', 1;
    SELECT TOP (200) p.id, p.visitor_username, p.visitor_id,
           p.customer_name, p.customer_code, p.grand_total, p.status,
           p.created_at, p.approval_reason, COUNT_BIG(i.id) AS item_count
    FROM dbo.meelano_prefactors p
    LEFT JOIN dbo.meelano_prefactor_items i ON i.prefactor_id = p.id
    WHERE p.id < @before_id
    GROUP BY p.id, p.visitor_username, p.visitor_id, p.customer_name,
             p.customer_code, p.grand_total, p.status, p.created_at, p.approval_reason
    ORDER BY p.id DESC;
END;
GO
/* Exact-ID lookup; does not expose tables directly or grant permissions. */
CREATE OR ALTER PROCEDURE meelano_sales_manager.find_prefactor @prefactor_id bigint
WITH EXECUTE AS OWNER
AS
BEGIN
    SET NOCOUNT ON;
    EXEC meelano_sales_manager.assert_access;
    IF @prefactor_id IS NULL OR @prefactor_id <= 0 THROW 51005, 'Invalid prefactor id.', 1;
    SELECT p.id, p.visitor_username, p.visitor_id, p.customer_name, p.customer_code,
           p.grand_total, p.status, p.created_at, p.approval_reason, COUNT_BIG(i.id) AS item_count
    FROM dbo.meelano_prefactors p
    LEFT JOIN dbo.meelano_prefactor_items i ON i.prefactor_id = p.id
    WHERE p.id = @prefactor_id
    GROUP BY p.id, p.visitor_username, p.visitor_id, p.customer_name,
             p.customer_code, p.grand_total, p.status, p.created_at, p.approval_reason;
END;
GO
CREATE OR ALTER PROCEDURE meelano_sales_manager.prefactor_items @prefactor_id bigint
WITH EXECUTE AS OWNER
AS
BEGIN
    SET NOCOUNT ON;
    EXEC meelano_sales_manager.assert_access;
    IF @prefactor_id IS NULL OR @prefactor_id <= 0 THROW 51003, 'Invalid prefactor id.', 1;
    SELECT product_name, qty, unit, price, amount
    FROM dbo.meelano_prefactor_items
    WHERE prefactor_id = @prefactor_id ORDER BY id;
END;
GO
/* Deliberately no GRANTs and no approval/write procedures. */

/* Experimental directory only; status is returned unchanged, not interpreted. */
CREATE OR ALTER PROCEDURE meelano_sales_manager.list_visitors
WITH EXECUTE AS OWNER
AS
BEGIN
    SET NOCOUNT ON;
    EXEC meelano_sales_manager.assert_access;
    SELECT TOP (200) vis_rdf, vis_name, active
    FROM dbo.visitors ORDER BY vis_rdf;
END;
GO
/* As above, no GRANTs are made by this script. */

/* All stored prefactors, including drafts and every status: not invoiced sales. */
CREATE OR ALTER PROCEDURE meelano_sales_manager.prefactor_summary
WITH EXECUTE AS OWNER
AS
BEGIN
    SET NOCOUNT ON;
    EXEC meelano_sales_manager.assert_access;
    SELECT COUNT_BIG(*) AS total_count,
           COUNT_BIG(grand_total) AS amount_count,
           SUM(grand_total) AS amount_sum
    FROM dbo.meelano_prefactors;
END;
GO
/* No grants or write operations. */

/* Minimal customer directory; no contact information or financial details. */
CREATE OR ALTER PROCEDURE meelano_sales_manager.list_customers
WITH EXECUTE AS OWNER
AS
BEGIN
    SET NOCOUNT ON;
    EXEC meelano_sales_manager.assert_access;
    SELECT TOP (200) SHMO, MONAME, code, active
    FROM dbo.CUSTOMERS ORDER BY SHMO;
END;
GO
/* No automatic GRANT; deploy only to a reviewed test environment. */

/* Minimal visitor-submitted customer requests. No contact data, notes, decisions or writes. */
CREATE OR ALTER PROCEDURE meelano_sales_manager.recent_customer_requests
WITH EXECUTE AS OWNER
AS
BEGIN
    SET NOCOUNT ON;
    EXEC meelano_sales_manager.assert_access;
    SELECT TOP (200) id, visitor_username, visitor_name, customer_name, status, created_at
    FROM dbo.meelano_customer_requests ORDER BY id DESC;
END;
GO
/* Top 50 groups by known line amounts. All statuses, including drafts; not finalized sales. */
CREATE OR ALTER PROCEDURE meelano_sales_manager.prefactor_products
WITH EXECUTE AS OWNER
AS
BEGIN
    SET NOCOUNT ON;
    EXEC meelano_sales_manager.assert_access;
    SELECT TOP (50) i.product_code, i.product_name, i.unit,
           COUNT_BIG(*) AS line_count, COUNT_BIG(i.qty) AS quantity_count,
           COUNT_BIG(i.amount) AS amount_count, SUM(i.qty) AS quantity_sum,
           SUM(i.amount) AS amount_sum
    FROM dbo.meelano_prefactor_items i
    INNER JOIN dbo.meelano_prefactors p ON p.id = i.prefactor_id
    GROUP BY i.product_code, i.product_name, i.unit
    ORDER BY CASE WHEN SUM(i.amount) IS NULL THEN 1 ELSE 0 END,
             SUM(i.amount) DESC, i.product_code, i.product_name, i.unit;
END;
GO
/* No automatic GRANT; review and test before deployment. */

/* Read-only visit results; no coordinates, notes or tracking. */
CREATE OR ALTER PROCEDURE meelano_sales_manager.recent_visits
WITH EXECUTE AS OWNER
AS
BEGIN
    SET NOCOUNT ON;
    EXEC meelano_sales_manager.assert_access;
    SELECT TOP (200) id, visitor_username, customer_name, result, created_at
    FROM dbo.meelano_visit_results ORDER BY id DESC;
END;
GO
/* No automatic GRANT; review and test before deployment. */

/* Explicitly requested historic coordinate for one visit. No notes, bulk tracking, or GRANT. */
CREATE OR ALTER PROCEDURE meelano_sales_manager.visit_coordinates @visit_id bigint
WITH EXECUTE AS OWNER
AS
BEGIN
    SET NOCOUNT ON;
    EXEC meelano_sales_manager.assert_access;
    IF @visit_id IS NULL OR @visit_id <= 0 THROW 51006, 'Invalid visit id.', 1;
    SELECT id, lat, lng FROM dbo.meelano_visit_results WHERE id = @visit_id;
END;
GO
/* Individual raw goal definitions only: no inferred period, scope or achievement. */
CREATE OR ALTER PROCEDURE meelano_sales_manager.visitor_goals
WITH EXECUTE AS OWNER
AS
BEGIN
    SET NOCOUNT ON;
    EXEC meelano_sales_manager.assert_access;
    SELECT TOP (200) g.rdf, g.vis_rdf, v.vis_name, g.baze_rdf, g.mab, g.ted, g.Active,
           g.CustomerGroupRdf, g.KalaGroupRdf, g.InventoryID, g.ProvinceID, g.CityID,
           g.RegionID, g.PathID, g.SysID, g.QuarterID
    FROM dbo.vis_goals g
    LEFT JOIN dbo.visitors v ON v.vis_rdf = g.vis_rdf
    ORDER BY g.rdf DESC;
END;
GO
/* No automatic GRANT; review and test before deployment. */

/* Raw route assignments, ordered by record id, not by date or completion. */
CREATE OR ALTER PROCEDURE meelano_sales_manager.route_assignments
WITH EXECUTE AS OWNER
AS
BEGIN
    SET NOCOUNT ON;
    EXEC meelano_sales_manager.assert_access;
    SELECT TOP (200) d.ID, d.Date_, d.VisRdf, v.vis_name, d.MasirRdf, m.name AS route_name,
           d.CityRdf, d.RegionRdf, d.QuarterID
    FROM dbo.MasirDay d
    LEFT JOIN dbo.visitors v ON v.vis_rdf = d.VisRdf
    LEFT JOIN dbo.masir m ON m.rdf_masir = d.MasirRdf
    ORDER BY d.ID DESC;
END;
GO
/* No automatic GRANT; review and test before deployment. */

/* Bounded read-only excerpts, with an explicit truncation flag. No message send/write. */
CREATE OR ALTER PROCEDURE meelano_sales_manager.recent_day_reports
WITH EXECUTE AS OWNER
AS
BEGIN
    SET NOCOUNT ON;
    EXEC meelano_sales_manager.assert_access;
    SELECT TOP (100) id, visitor_username, visitor_id, created_at,
           LEFT(report_text, 1000) AS report_excerpt,
           CASE WHEN report_text IS NOT NULL AND DATALENGTH(report_text) > DATALENGTH(LEFT(report_text, 1000))
                THEN CAST(1 AS bit) ELSE CAST(0 AS bit) END AS truncated
    FROM dbo.meelano_day_reports ORDER BY id DESC;
END;
GO
/* No automatic GRANT; review and test before deployment. */

/* Shared chat; exclude deleted and future-scheduled messages. No attachments or writes. */
CREATE OR ALTER PROCEDURE meelano_sales_manager.recent_messages
WITH EXECUTE AS OWNER
AS
BEGIN
    SET NOCOUNT ON;
    EXEC meelano_sales_manager.assert_access;
    SELECT TOP (100) id, sender, display_name, kind, created_at, pinned,
           LEFT(body, 1000) AS body_excerpt,
           CASE WHEN body IS NOT NULL AND DATALENGTH(body) > DATALENGTH(LEFT(body, 1000))
                THEN CAST(1 AS bit) ELSE CAST(0 AS bit) END AS truncated
    FROM dbo.meelano_chat_messages
    WHERE deleted = 0 AND (scheduled_at IS NULL OR scheduled_at <= SYSDATETIME())
    ORDER BY pinned DESC, created_at DESC, id DESC;
END;
GO
/* No automatic GRANT; review shared-chat access and test before deployment. */

/* Current workflow counters, not deadlines or push notifications. */
CREATE OR ALTER PROCEDURE meelano_sales_manager.prefactor_alert_counts
WITH EXECUTE AS OWNER
AS
BEGIN
    SET NOCOUNT ON;
    EXEC meelano_sales_manager.assert_access;
    SELECT COUNT_BIG(*) AS total_count,
           COUNT_BIG(CASE WHEN status = N'pending_approval' THEN 1 END) AS pending_count,
           COUNT_BIG(CASE WHEN status = N'needs_revision' THEN 1 END) AS revision_count
    FROM dbo.meelano_prefactors;
END;
GO
/* No automatic GRANT; review and test before deployment. */
