/* Synthetic fixtures only. This is not an Atiran database or a production migration. */
CREATE TABLE dbo.Roles(id int NOT NULL PRIMARY KEY, name nvarchar(30) NOT NULL);
CREATE TABLE dbo.sys_users(user_id int NOT NULL PRIMARY KEY, role_id int NULL, active bit NULL, IsLocked bit NULL);
CREATE TABLE dbo.meelano_prefactors(id bigint NOT NULL PRIMARY KEY, visitor_username nvarchar(160), visitor_id nvarchar(80), customer_name nvarchar(250), customer_code nvarchar(100), grand_total decimal(19,2), status nvarchar(30), created_at datetime2, approval_reason nvarchar(700), ready_for_invoice bit NOT NULL DEFAULT 0, updated_at datetime2 NULL);
CREATE TABLE dbo.meelano_prefactor_items(id bigint NOT NULL PRIMARY KEY, prefactor_id bigint, product_code nvarchar(100), product_name nvarchar(500), unit nvarchar(80), qty decimal(19,4), price decimal(19,2), amount decimal(19,2));
CREATE TABLE dbo.visitors(vis_rdf int NOT NULL PRIMARY KEY, vis_name nvarchar(100), active char(1));
CREATE TABLE dbo.vis_goals(rdf int NOT NULL PRIMARY KEY, vis_rdf int, baze_rdf int, mab money, ted decimal(18,3), Active bit, CustomerGroupRdf int, KalaGroupRdf int, InventoryID bigint, ProvinceID int, CityID int, RegionID int, PathID int, SysID int, QuarterID int);
CREATE TABLE dbo.MasirDay(ID int NOT NULL PRIMARY KEY, Date_ varchar(10), VisRdf int, MasirRdf int, CityRdf int, RegionRdf int, QuarterID int);
CREATE TABLE dbo.masir(rdf_masir int NOT NULL PRIMARY KEY, name nvarchar(70));
CREATE TABLE dbo.CUSTOMERS(SHMO int NOT NULL PRIMARY KEY, MONAME nvarchar(500), code nvarchar(250), active char(1));
CREATE TABLE dbo.meelano_visit_results(id bigint NOT NULL PRIMARY KEY, visitor_username nvarchar(160), customer_name nvarchar(250), result nvarchar(120), created_at datetime2, lat float NULL, lng float NULL);
CREATE TABLE dbo.meelano_day_reports(id bigint NOT NULL PRIMARY KEY, visitor_username nvarchar(160), visitor_id nvarchar(80), report_text nvarchar(max), created_at datetime2);
CREATE TABLE dbo.meelano_chat_messages(id bigint NOT NULL PRIMARY KEY, sender nvarchar(120), display_name nvarchar(220), kind nvarchar(30), body nvarchar(max), created_at datetime2, pinned bit, deleted bit, scheduled_at datetime2);

CREATE TABLE dbo.meelano_customer_requests(id bigint NOT NULL PRIMARY KEY, visitor_username nvarchar(160), visitor_name nvarchar(250), customer_name nvarchar(1000) NOT NULL, status nvarchar(20) NOT NULL, created_at datetime NOT NULL, mobile nvarchar(60) NULL, note nvarchar(2000) NULL);
