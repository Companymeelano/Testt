#!/usr/bin/env python3
"""Run against an ephemeral local SQL Server. Never point this at a real server.

Creates a database and logins, and inserts synthetic fixtures. MSSQL_SA_PASSWORD
must be generated for the disposable instance. No customer backups or secrets.
"""
import os
import re
import secrets
import time
import unittest
from decimal import Decimal
from pathlib import Path

import pytds

DB = 'arena_sales_synthetic'
SA_PASSWORD = os.environ['MSSQL_SA_PASSWORD']
USER_PASSWORD = 'Synthetic!' + secrets.token_hex(20) + 'aA1'
HERE = Path(__file__).resolve().parent
SERVER = '127.0.0.1'


def connect(user, password, database=DB):
    return pytds.connect(server=SERVER, port=1433, database=database, user=user, password=password,
                         login_timeout=3, timeout=20, autocommit=True)


def execute(conn, sql, params=None):
    with conn.cursor() as c:
        c.execute(sql, params or ())


def query(conn, sql, params=None):
    with conn.cursor() as c:
        c.execute(sql, params or ())
        return c.fetchall()


def wait_for_server():
    deadline = time.monotonic() + 180
    last = None
    while time.monotonic() < deadline:
        try:
            return connect('sa', SA_PASSWORD, 'master')
        except Exception as exc:
            last = exc
            time.sleep(2)
    raise RuntimeError('Synthetic SQL Server did not become ready') from last


def prepare():
    with wait_for_server() as master:
        execute(master, 'CREATE DATABASE [' + DB + ']')
        for login in ('synth_manager', 'synth_admin', 'synth_locked', 'synth_inactive', 'synth_unbound', 'synth_null'):
            # A generated, disposable alphanumeric password; never an actual user credential.
            execute(master, "CREATE LOGIN [" + login + "] WITH PASSWORD = '" + USER_PASSWORD + "', CHECK_POLICY = OFF")
    with connect('sa', SA_PASSWORD) as c:
        execute(c, (HERE / 'synthetic_schema.sql').read_text(encoding='utf-8'))
        contract = (HERE.parent / '001_manager_read_contract.sql').read_text(encoding='utf-8')
        for batch in re.split(r'^\s*GO\s*$', contract, flags=re.MULTILINE | re.IGNORECASE):
            if batch.strip():
                execute(c, batch)
        execute(c, """
        INSERT dbo.Roles(id,name) VALUES (1,N'Administrator'),(2,N'Sales manager');
        INSERT dbo.sys_users(user_id,role_id,active,IsLocked) VALUES
          (1,2,1,0),(2,1,1,0),(3,2,1,1),(4,2,0,0),(5,2,NULL,0);
        INSERT meelano_sales_manager.allowed_role(role_id,enabled) VALUES (2,1);
        INSERT meelano_sales_manager.login_binding(login_sid,atiran_user_id,enabled) VALUES
          (SUSER_SID(N'synth_manager'),1,1),(SUSER_SID(N'synth_admin'),2,1),
          (SUSER_SID(N'synth_locked'),3,1),(SUSER_SID(N'synth_inactive'),4,1),
          (SUSER_SID(N'synth_null'),5,1);
        INSERT dbo.meelano_prefactors VALUES
          (1,N'visitor',N'11',N'customer',N'C1',10.25,N'pending_approval',SYSDATETIME(),NULL),
          (2,N'visitor',N'11',N'customer',N'C1',NULL,N'needs_revision',SYSDATETIME(),N'edit'),
          (3,N'visitor',N'11',N'customer',N'C1',5.00,N'draft',SYSDATETIME(),NULL);
        INSERT dbo.meelano_prefactor_items VALUES
          (1,1,N'P1',N'item',N'piece',1.5000,2.00,3.00),
          (2,2,N'P1',N'item',N'piece',NULL,2.00,NULL);
        INSERT dbo.visitors VALUES(11,N'visitor',N'T');
        INSERT dbo.CUSTOMERS VALUES(21,N'customer',N'C1',N'T');
        INSERT dbo.masir VALUES(31,N'route');
        INSERT dbo.MasirDay VALUES(41,'1405/08/01',11,31,1,2,3);
        INSERT dbo.vis_goals VALUES(51,11,1,100.50,2.500,1,NULL,NULL,NULL,0,0,0,0,NULL,0);
        INSERT dbo.meelano_visit_results VALUES(61,N'visitor',N'customer',N'visited',SYSDATETIME());
        INSERT dbo.meelano_day_reports VALUES(71,N'visitor',N'11',REPLICATE(CAST(N'X' AS nvarchar(max)),1001),SYSDATETIME());
        INSERT dbo.meelano_chat_messages VALUES
          (81,N'visitor',N'Visitor',N'text',N'visible',SYSDATETIME(),0,0,NULL),
          (82,N'visitor',N'Visitor',N'text',N'deleted',SYSDATETIME(),0,1,NULL),
          (83,N'visitor',N'Visitor',N'text',N'future',SYSDATETIME(),0,0,DATEADD(day,1,SYSDATETIME())),
          (84,N'visitor',N'Visitor',N'text',REPLICATE(CAST(N'Z' AS nvarchar(max)),1001),SYSDATETIME(),1,0,NULL);
        CREATE ROLE synthetic_app;
        """)
        procedures = ('list_prefactors', 'prefactor_items', 'list_visitors', 'prefactor_summary', 'list_customers',
                      'prefactor_products', 'recent_visits', 'visitor_goals', 'route_assignments', 'recent_day_reports',
                      'recent_messages', 'prefactor_alert_counts')
        for proc in procedures:
            execute(c, 'GRANT EXECUTE ON OBJECT::meelano_sales_manager.[' + proc + '] TO synthetic_app')
        for login in ('synth_manager', 'synth_admin', 'synth_locked', 'synth_inactive', 'synth_unbound', 'synth_null'):
            execute(c, 'CREATE USER [' + login + '] FOR LOGIN [' + login + ']')
            execute(c, 'ALTER ROLE synthetic_app ADD MEMBER [' + login + ']')


class ContractTests(unittest.TestCase):
    def test_authorized_reads_and_amounts(self):
        with connect('synth_manager', USER_PASSWORD) as c:
            self.assertEqual(3, len(query(c, 'EXEC meelano_sales_manager.list_prefactors')))
            self.assertEqual(1, len(query(c, 'EXEC meelano_sales_manager.prefactor_items 1')))
            self.assertEqual((3, 2, Decimal('15.25')), query(c, 'EXEC meelano_sales_manager.prefactor_summary')[0])
            self.assertEqual((3, 1, 1), query(c, 'EXEC meelano_sales_manager.prefactor_alert_counts')[0])
            self.assertEqual(1, len(query(c, 'EXEC meelano_sales_manager.list_visitors')))
            self.assertEqual(1, len(query(c, 'EXEC meelano_sales_manager.list_customers')))
            product = query(c, 'EXEC meelano_sales_manager.prefactor_products')[0]
            self.assertEqual((2, 1, 1), product[3:6])
            self.assertEqual(Decimal('1.5000'), product[6]); self.assertEqual(Decimal('3.00'), product[7])
            self.assertEqual(1, len(query(c, 'EXEC meelano_sales_manager.recent_visits')))
            self.assertEqual(1, len(query(c, 'EXEC meelano_sales_manager.visitor_goals')))
            self.assertEqual(1, len(query(c, 'EXEC meelano_sales_manager.route_assignments')))
            report = query(c, 'EXEC meelano_sales_manager.recent_day_reports')[0]
            self.assertEqual(1000, len(report[4])); self.assertTrue(report[5])
            messages = query(c, 'EXEC meelano_sales_manager.recent_messages')
            self.assertEqual([84, 81], [row[0] for row in messages])
            self.assertEqual(1000, len(messages[0][6])); self.assertTrue(messages[0][7])

    def test_denied_roles_and_missing_bindings(self):
        calls = ('list_prefactors', 'prefactor_items 1', 'list_visitors', 'prefactor_summary', 'list_customers',
                 'prefactor_products', 'recent_visits', 'visitor_goals', 'route_assignments', 'recent_day_reports',
                 'recent_messages', 'prefactor_alert_counts')
        for login in ('synth_admin', 'synth_locked', 'synth_inactive', 'synth_unbound', 'synth_null'):
            for call in calls:
                # Use a fresh real login; SQL impersonation does not change ORIGINAL_LOGIN().
                with self.subTest(login=login, call=call), connect(login, USER_PASSWORD) as c:
                    with self.assertRaises(pytds.Error):
                        query(c, 'EXEC meelano_sales_manager.' + call)

    def test_account_cannot_bypass_procedures_or_modify_policy(self):
        with connect('synth_manager', USER_PASSWORD) as c:
            with self.assertRaises(pytds.Error):
                query(c, 'SELECT * FROM dbo.meelano_prefactors')
            with self.assertRaises(pytds.Error):
                execute(c, 'UPDATE meelano_sales_manager.allowed_role SET enabled=1')
            with self.assertRaises(pytds.Error):
                execute(c, "UPDATE dbo.meelano_prefactors SET status=N'approved' WHERE id=1")

    def test_invalid_item_identifier_fails(self):
        with connect('synth_manager', USER_PASSWORD) as c:
            with self.assertRaises(pytds.Error):
                query(c, 'EXEC meelano_sales_manager.prefactor_items 0')

    def test_role_lock_and_role_policy_changes_take_effect(self):
        with connect('synth_manager', USER_PASSWORD) as manager, connect('sa', SA_PASSWORD) as admin:
            for statement, restore in (
                ('UPDATE dbo.sys_users SET role_id=1 WHERE user_id=1', 'UPDATE dbo.sys_users SET role_id=2 WHERE user_id=1'),
                ('UPDATE dbo.sys_users SET IsLocked=1 WHERE user_id=1', 'UPDATE dbo.sys_users SET IsLocked=0 WHERE user_id=1'),
                ('UPDATE dbo.sys_users SET active=NULL WHERE user_id=1', 'UPDATE dbo.sys_users SET active=1 WHERE user_id=1'),
                ('UPDATE meelano_sales_manager.allowed_role SET enabled=0 WHERE role_id=2', 'UPDATE meelano_sales_manager.allowed_role SET enabled=1 WHERE role_id=2'),
            ):
                with self.subTest(statement=statement):
                    try:
                        execute(admin, statement)
                        with self.assertRaises(pytds.Error):
                            query(manager, 'EXEC meelano_sales_manager.prefactor_summary')
                    finally:
                        execute(admin, restore)
                    self.assertEqual(3, query(manager, 'EXEC meelano_sales_manager.prefactor_summary')[0][0])

    def test_bounded_directories(self):
        with connect('sa', SA_PASSWORD) as admin:
            try:
                execute(admin, """
                  WITH n AS (SELECT TOP (205) ROW_NUMBER() OVER (ORDER BY (SELECT NULL)) AS i FROM sys.all_objects)
                  INSERT dbo.CUSTOMERS(SHMO,MONAME,code,active)
                  SELECT 1000+i,N'synthetic',N'test',N'T' FROM n;
                """)
                with connect('synth_manager', USER_PASSWORD) as manager:
                    rows = query(manager, 'EXEC meelano_sales_manager.list_customers')
                    self.assertEqual(200, len(rows))
                    self.assertEqual(21, rows[0][0])
                    self.assertEqual(1199, rows[-1][0])
            finally:
                execute(admin, 'DELETE dbo.CUSTOMERS WHERE SHMO >= 1000')

    def test_revocation_denies_next_request(self):
        with connect('synth_manager', USER_PASSWORD) as manager, connect('sa', SA_PASSWORD) as admin:
            self.assertEqual(3, len(query(manager, 'EXEC meelano_sales_manager.list_prefactors')))
            try:
                execute(admin, 'UPDATE meelano_sales_manager.login_binding SET enabled=0 WHERE atiran_user_id=1')
                with self.assertRaises(pytds.Error):
                    query(manager, 'EXEC meelano_sales_manager.list_prefactors')
            finally:
                execute(admin, 'UPDATE meelano_sales_manager.login_binding SET enabled=1 WHERE atiran_user_id=1')


if __name__ == '__main__':
    prepare()
    unittest.main(verbosity=2)
