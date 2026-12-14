#!/usr/bin/env python3
"""Run against an ephemeral local SQL Server. Never point this at a real server.

Creates a database and logins, and inserts synthetic fixtures. MSSQL_SA_PASSWORD
must be generated for the disposable instance. No customer backups or secrets.
"""
import os
import re
import secrets
import time
import sys
import subprocess
import traceback
import unittest
import uuid
from concurrent.futures import ThreadPoolExecutor
from threading import Barrier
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
        for filename in ('001_manager_read_contract.sql', '002_prefactor_decisions_draft.sql'):
            contract = (HERE.parent / filename).read_text(encoding='utf-8')
            for batch in re.split(r'^\s*GO\s*$', contract, flags=re.MULTILINE | re.IGNORECASE):
                if batch.strip():
                    execute(c, batch)
        if query(c, 'SELECT enabled FROM meelano_sales_manager.test_write_policy WHERE singleton_id=1') != [(False,)]:
            raise AssertionError('Test-write policy did not default to disabled')
        # Explicitly enable only for this isolated, synthetic SQL Server fixture.
        execute(c, 'UPDATE meelano_sales_manager.test_write_policy SET enabled=1 WHERE singleton_id=1')
        execute(c, """
        INSERT dbo.Roles(id,name) VALUES (1,N'Administrator'),(2,N'Sales manager');
        INSERT dbo.sys_users(user_id,role_id,active,IsLocked) VALUES
          (1,2,1,0),(2,1,1,0),(3,2,1,1),(4,2,0,0),(5,2,NULL,0);
        INSERT meelano_sales_manager.allowed_role(role_id,enabled) VALUES (2,1);
        INSERT meelano_sales_manager.login_binding(login_sid,atiran_user_id,enabled) VALUES
          (SUSER_SID(N'synth_manager'),1,1),(SUSER_SID(N'synth_admin'),2,1),
          (SUSER_SID(N'synth_locked'),3,1),(SUSER_SID(N'synth_inactive'),4,1),
          (SUSER_SID(N'synth_null'),5,1);
        INSERT dbo.meelano_prefactors(id,visitor_username,visitor_id,customer_name,customer_code,grand_total,status,created_at,approval_reason) VALUES
          (1,N'visitor',N'11',N'customer',N'C1',10.25,N'pending_approval',SYSDATETIME(),NULL),
          (2,N'visitor',N'11',N'customer',N'C1',NULL,N'needs_revision',SYSDATETIME(),N'edit'),
          (3,N'visitor',N'11',N'customer',N'C1',5.00,N'draft',SYSDATETIME(),NULL);
        INSERT dbo.meelano_prefactor_items VALUES
          (1,1,N'P1',N'item',N'piece',1.5000,2.00,3.00),
          (2,2,N'P1',N'item',N'piece',NULL,2.00,NULL);
        INSERT dbo.visitors VALUES(11,N'visitor',N'T');
        INSERT dbo.CUSTOMERS VALUES(21,N'customer',N'C1',N'T');
        INSERT dbo.meelano_customer_requests VALUES(71,N'visitor',N'Visitor',N'Synthetic prospect',N'pending',SYSDATETIME(),N'private-phone',N'private-note');
        INSERT dbo.masir VALUES(31,N'route');
        INSERT dbo.MasirDay VALUES(41,'1405/08/01',11,31,1,2,3);
        INSERT dbo.vis_goals VALUES(51,11,1,100.50,2.500,1,NULL,NULL,NULL,0,0,0,0,NULL,0);
        INSERT dbo.meelano_visit_results VALUES(61,N'visitor',N'customer',N'visited',SYSDATETIME(),35.7,51.4);
        INSERT dbo.meelano_day_reports VALUES(71,N'visitor',N'11',REPLICATE(CAST(N'X' AS nvarchar(max)),1001),SYSDATETIME());
        INSERT dbo.meelano_chat_messages VALUES
          (81,N'visitor',N'Visitor',N'text',N'visible',SYSDATETIME(),0,0,NULL),
          (82,N'visitor',N'Visitor',N'text',N'deleted',SYSDATETIME(),0,1,NULL),
          (83,N'visitor',N'Visitor',N'text',N'future',SYSDATETIME(),0,0,DATEADD(day,1,SYSDATETIME())),
          (84,N'visitor',N'Visitor',N'text',REPLICATE(CAST(N'Z' AS nvarchar(max)),1001),SYSDATETIME(),1,0,NULL);
        CREATE ROLE synthetic_app;
        """)
        procedures = ('check_access', 'list_prefactors', 'list_prefactors_before', 'find_prefactor', 'prefactor_items', 'list_visitors', 'prefactor_summary', 'list_customers', 'recent_customer_requests',
                      'prefactor_products', 'recent_visits', 'visit_coordinates', 'visitor_goals', 'route_assignments', 'recent_day_reports',
                      'recent_messages', 'prefactor_alert_counts', 'review_prefactor_draft', 'decide_prefactor_draft', 'check_decision_request_draft')
        for proc in procedures:
            execute(c, 'GRANT EXECUTE ON OBJECT::meelano_sales_manager.[' + proc + '] TO synthetic_app')
        for login in ('synth_manager', 'synth_admin', 'synth_locked', 'synth_inactive', 'synth_unbound', 'synth_null'):
            execute(c, 'CREATE USER [' + login + '] FOR LOGIN [' + login + ']')
            execute(c, 'ALTER ROLE synthetic_app ADD MEMBER [' + login + ']')


class ContractTests(unittest.TestCase):
    def test_authorized_reads_and_amounts(self):
        with connect('synth_manager', USER_PASSWORD) as c:
            self.assertEqual([(1,)], query(c, 'EXEC meelano_sales_manager.check_access'))
            self.assertEqual(3, len(query(c, 'EXEC meelano_sales_manager.list_prefactors')))
            self.assertEqual(1, len(query(c, 'EXEC meelano_sales_manager.prefactor_items 1')))
            self.assertEqual((3, 2, Decimal('15.25')), query(c, 'EXEC meelano_sales_manager.prefactor_summary')[0])
            self.assertEqual((3, 1, 1), query(c, 'EXEC meelano_sales_manager.prefactor_alert_counts')[0])
            self.assertEqual(1, len(query(c, 'EXEC meelano_sales_manager.list_visitors')))
            self.assertEqual(1, len(query(c, 'EXEC meelano_sales_manager.list_customers')))
            requests = query(c, 'EXEC meelano_sales_manager.recent_customer_requests')
            self.assertEqual(1, len(requests)); self.assertEqual(6, len(requests[0]))
            self.assertEqual(('visitor', 'Visitor', 'Synthetic prospect', 'pending'), requests[0][1:5])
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
        calls = ('check_access', 'list_prefactors', 'list_prefactors_before 3', 'find_prefactor 1', 'prefactor_items 1', 'list_visitors', 'prefactor_summary', 'list_customers', 'recent_customer_requests',
                 'prefactor_products', 'recent_visits', 'visit_coordinates 61', 'visitor_goals', 'route_assignments', 'recent_day_reports',
                 'recent_messages', 'prefactor_alert_counts')
        for login in ('synth_admin', 'synth_locked', 'synth_inactive', 'synth_unbound', 'synth_null'):
            for call in calls:
                # Use a fresh real login; SQL impersonation does not change ORIGINAL_LOGIN().
                with self.subTest(login=login, call=call), connect(login, USER_PASSWORD) as c:
                    with self.assertRaises(pytds.Error):
                        query(c, 'EXEC meelano_sales_manager.' + call)

    def test_single_visit_coordinates_are_authorized_and_not_bulk(self):
        with connect('synth_manager', USER_PASSWORD) as manager, connect('sa', SA_PASSWORD) as admin:
            coords = query(manager, 'EXEC meelano_sales_manager.visit_coordinates %s', (61,))
            self.assertEqual(1, len(coords)); self.assertEqual(61, coords[0][0])
            self.assertAlmostEqual(35.7, coords[0][1]); self.assertAlmostEqual(51.4, coords[0][2])
            self.assertEqual([], query(manager, 'EXEC meelano_sales_manager.visit_coordinates %s', (999999,)))
            for invalid in (0, -1, None):
                with self.assertRaises(pytds.Error): query(manager, 'EXEC meelano_sales_manager.visit_coordinates %s', (invalid,))
            with self.assertRaises(pytds.Error): query(manager, 'SELECT lat,lng FROM dbo.meelano_visit_results')
            try:
                execute(admin, 'UPDATE dbo.meelano_visit_results SET lat=NULL WHERE id=61')
                self.assertIsNone(query(manager, 'EXEC meelano_sales_manager.visit_coordinates 61')[0][1])
            finally:
                execute(admin, 'UPDATE dbo.meelano_visit_results SET lat=35.7 WHERE id=61')

    def test_exact_prefactor_lookup(self):
        with connect('synth_manager', USER_PASSWORD) as manager:
            found = query(manager, 'EXEC meelano_sales_manager.find_prefactor %s', (1,))
            self.assertEqual(1, len(found)); self.assertEqual(1, found[0][0]); self.assertEqual(1, found[0][-1])
            self.assertEqual([], query(manager, 'EXEC meelano_sales_manager.find_prefactor %s', (999999,)))
            for invalid in (0, -1, None):
                with self.assertRaises(pytds.Error):
                    query(manager, 'EXEC meelano_sales_manager.find_prefactor %s', (invalid,))

    def test_prefactor_keyset_pagination_and_invalid_cursor(self):
        with connect('sa', SA_PASSWORD) as admin, connect('synth_manager', USER_PASSWORD) as manager:
            try:
                execute(admin, """
                  WITH n AS (SELECT TOP (205) ROW_NUMBER() OVER (ORDER BY (SELECT NULL)) AS i FROM sys.all_objects)
                  INSERT dbo.meelano_prefactors(id, status) SELECT 10000+i,N'draft' FROM n;
                """)
                first = query(manager, 'EXEC meelano_sales_manager.list_prefactors')
                self.assertEqual(200, len(first))
                second = query(manager, 'EXEC meelano_sales_manager.list_prefactors_before %s', (first[-1][0],))
                ids = [row[0] for row in first + second]
                self.assertEqual(208, len(ids)); self.assertEqual(sorted(ids, reverse=True), ids)
                self.assertEqual(len(ids), len(set(ids)))
                self.assertEqual([], query(manager, 'EXEC meelano_sales_manager.list_prefactors_before 1'))
                for cursor in (0, -1, None):
                    with self.assertRaises(pytds.Error):
                        query(manager, 'EXEC meelano_sales_manager.list_prefactors_before %s', (cursor,))
            finally:
                execute(admin, 'DELETE dbo.meelano_prefactors WHERE id BETWEEN 10001 AND 10205')

    def test_account_cannot_bypass_procedures_or_modify_policy(self):
        with connect('synth_manager', USER_PASSWORD) as c:
            with self.assertRaises(pytds.Error):
                query(c, 'SELECT * FROM dbo.meelano_prefactors')
            with self.assertRaises(pytds.Error):
                query(c, 'SELECT * FROM dbo.meelano_customer_requests')
            with self.assertRaises(pytds.Error):
                execute(c, 'UPDATE meelano_sales_manager.allowed_role SET enabled=1')
            with self.assertRaises(pytds.Error):
                execute(c, 'UPDATE meelano_sales_manager.test_write_policy SET enabled=1')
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
                            query(manager, 'EXEC meelano_sales_manager.check_access')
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


class DecisionDraftTests(unittest.TestCase):
    def setUp(self):
        with connect('sa', SA_PASSWORD) as admin:
            execute(admin, """
              INSERT dbo.meelano_prefactors(id,visitor_username,visitor_id,customer_name,customer_code,grand_total,status,created_at,approval_reason)
              VALUES(901,N'visitor',N'11',N'customer',N'C1',10.25,N'pending_approval',SYSDATETIME(),NULL);
              INSERT dbo.meelano_prefactor_items(id,prefactor_id,product_code,product_name,unit,qty,price,amount)
              VALUES(901,901,N'P1',N'item',N'piece',1.5,2.00,3.00);
            """)

    def tearDown(self):
        with connect('sa', SA_PASSWORD) as admin:
            execute(admin, 'DELETE meelano_sales_manager.decision_audit WHERE prefactor_id=901')
            execute(admin, 'DELETE dbo.meelano_prefactor_items WHERE prefactor_id=901')
            execute(admin, 'DELETE dbo.meelano_prefactors WHERE id=901')

    def review(self, connection):
        result = query(connection, 'EXEC meelano_sales_manager.review_prefactor_draft %s', (901,))
        self.assertEqual(1, len(result)); self.assertEqual(32, len(result[0][0]))
        self.assertIn('customer', str(result[0][1])); self.assertIn('item', str(result[0][2]))
        return result[0][0]

    def decide(self, connection, request, fingerprint, decision='approved', note=''):
        return query(connection, 'EXEC meelano_sales_manager.decide_prefactor_draft %s,%s,%s,%s,%s',
                     (str(request), 901, pytds.Binary(fingerprint), decision, note))

    def test_disabled_test_write_policy_blocks_changes_but_keeps_status_check_available(self):
        with connect('synth_manager', USER_PASSWORD) as manager, connect('sa', SA_PASSWORD) as admin:
            fingerprint = self.review(manager); request = uuid.uuid4()
            try:
                execute(admin, 'UPDATE meelano_sales_manager.test_write_policy SET enabled=0 WHERE singleton_id=1')
                with self.assertRaises(pytds.Error): self.decide(manager, request, fingerprint)
                result = query(manager, 'EXEC meelano_sales_manager.check_decision_request_draft %s,%s,%s,%s,%s',
                               (str(request), 901, pytds.Binary(fingerprint), 'approved', ''))
                self.assertEqual([(False,)], result)
                self.assertEqual('pending_approval', query(admin, 'SELECT status FROM dbo.meelano_prefactors WHERE id=901')[0][0])
                self.assertEqual(0, query(admin, 'SELECT COUNT(*) FROM meelano_sales_manager.decision_audit WHERE prefactor_id=901')[0][0])
            finally:
                execute(admin, 'UPDATE meelano_sales_manager.test_write_policy SET enabled=1 WHERE singleton_id=1')

    def test_approval_records_audit_and_retry_is_idempotent(self):
        with connect('synth_manager', USER_PASSWORD) as manager, connect('sa', SA_PASSWORD) as admin:
            fingerprint = self.review(manager); request = uuid.uuid4()
            self.assertFalse(self.decide(manager, request, fingerprint)[0][0])
            self.assertTrue(self.decide(manager, request, fingerprint)[0][0])
            with self.assertRaises(pytds.Error):
                self.decide(manager, request, fingerprint, note='different')
            self.assertEqual(('approved', True), query(admin, 'SELECT status,ready_for_invoice FROM dbo.meelano_prefactors WHERE id=901')[0])
            audit = query(admin, 'SELECT old_status,new_status,actor_user_id FROM meelano_sales_manager.decision_audit WHERE prefactor_id=901')
            self.assertEqual([('pending_approval', 'approved', 1)], audit)

    def test_recover_request_outcome_and_reject_wrong_identity_or_payload(self):
        with connect('synth_manager', USER_PASSWORD) as manager, connect('sa', SA_PASSWORD) as admin:
            fingerprint = self.review(manager); request = uuid.uuid4()
            sql = 'EXEC meelano_sales_manager.check_decision_request_draft %s,%s,%s,%s,%s'
            args = (str(request), 901, pytds.Binary(fingerprint), 'approved', '')
            self.assertEqual([(False,)], query(manager, sql, args))
            self.decide(manager, request, fingerprint)
            self.assertEqual([(True,)], query(manager, sql, args))
            with self.assertRaises(pytds.Error): query(manager, sql, (str(request), 901, pytds.Binary(fingerprint), 'approved', 'changed'))
            with self.assertRaises(pytds.Error): query(manager, sql, (str(request), 901, pytds.Binary(fingerprint), 'approved ', ''))
            with connect('synth_admin', USER_PASSWORD) as denied:
                with self.assertRaises(pytds.Error): query(denied, sql, args)
            try:
                execute(admin, 'UPDATE meelano_sales_manager.login_binding SET enabled=0 WHERE atiran_user_id=1')
                with self.assertRaises(pytds.Error): query(manager, sql, args)
            finally:
                execute(admin, 'UPDATE meelano_sales_manager.login_binding SET enabled=1 WHERE atiran_user_id=1')
            self.assertEqual(1, query(admin, 'SELECT COUNT(*) FROM meelano_sales_manager.decision_audit WHERE prefactor_id=901')[0][0])

    def test_repeat_request_concurrently_is_idempotent(self):
        with connect('synth_manager', USER_PASSWORD) as manager:
            fingerprint = self.review(manager)
        barrier = Barrier(2, timeout=10); request = uuid.uuid4()
        def attempt(_):
            with connect('synth_manager', USER_PASSWORD) as manager:
                barrier.wait()
                return bool(self.decide(manager, request, fingerprint)[0][0])
        with ThreadPoolExecutor(max_workers=2) as pool:
            self.assertEqual([False, True], sorted(pool.map(attempt, range(2))))
        with connect('sa', SA_PASSWORD) as admin:
            self.assertEqual(1, query(admin, 'SELECT COUNT(*) FROM meelano_sales_manager.decision_audit WHERE prefactor_id=901')[0][0])

    def test_revision_clears_ready_flag_and_records_reason(self):
        with connect('synth_manager', USER_PASSWORD) as manager, connect('sa', SA_PASSWORD) as admin:
            execute(admin, 'UPDATE dbo.meelano_prefactors SET ready_for_invoice=1 WHERE id=901')
            fingerprint = self.review(manager)
            self.assertFalse(self.decide(manager, uuid.uuid4(), fingerprint, 'needs_revision', 'please fix')[0][0])
            row = query(admin, 'SELECT status,ready_for_invoice,approval_reason FROM dbo.meelano_prefactors WHERE id=901')[0]
            self.assertEqual(('needs_revision', False, 'please fix'), row)

    def test_revoked_actor_cannot_submit_previously_reviewed_snapshot(self):
        with connect('synth_manager', USER_PASSWORD) as manager, connect('sa', SA_PASSWORD) as admin:
            fingerprint = self.review(manager)
            try:
                execute(admin, 'UPDATE dbo.sys_users SET role_id=1 WHERE user_id=1')
                with self.assertRaises(pytds.Error): self.decide(manager, uuid.uuid4(), fingerprint)
            finally:
                execute(admin, 'UPDATE dbo.sys_users SET role_id=2 WHERE user_id=1')
            self.assertEqual('pending_approval', query(admin, 'SELECT status FROM dbo.meelano_prefactors WHERE id=901')[0][0])
            self.assertEqual(0, query(admin, 'SELECT COUNT(*) FROM meelano_sales_manager.decision_audit WHERE prefactor_id=901')[0][0])

    def test_direct_customer_access_requires_sql_select(self):
        classpath = os.environ.get('JDBC_TEST_CLASSPATH')
        if not classpath: self.fail('Synthetic jTDS smoke-test classpath was not configured')
        env = os.environ.copy(); env['SYNTHETIC_SQL_PASSWORD'] = USER_PASSWORD
        def run(mode):
            result = subprocess.run(['java', '-cp', classpath, 'ir.meelano.salesmanager.DirectCustomersJdbcSmoke', mode],
                                    env=env, text=True, capture_output=True, timeout=60)
            if result.returncode: self.fail('Direct customer JDBC smoke failed:\n' + result.stdout + result.stderr)
        with connect('sa', SA_PASSWORD) as admin:
            run('denied')
            try:
                execute(admin, 'GRANT SELECT ON OBJECT::dbo.CUSTOMERS TO synth_manager')
                run('allowed')
            finally:
                execute(admin, 'REVOKE SELECT ON OBJECT::dbo.CUSTOMERS FROM synth_manager')
            run('denied')

    def test_jtds_review_and_idempotent_decision(self):
        classpath = os.environ.get('JDBC_TEST_CLASSPATH')
        if not classpath:
            self.fail('Synthetic jTDS smoke-test classpath was not configured')
        with connect('sa', SA_PASSWORD) as admin:
            try:
                execute(admin, """
                  INSERT dbo.meelano_prefactors(id,visitor_username,visitor_id,customer_name,customer_code,grand_total,status,created_at,approval_reason)
                  VALUES(902,N'visitor',N'11',N'customer',N'C1',10.25,N'pending_approval',SYSDATETIME(),NULL);
                  INSERT dbo.meelano_prefactor_items(id,prefactor_id,product_code,product_name,unit,qty,price,amount)
                  VALUES(902,902,N'P1',N'item',N'piece',1.5,2.00,3.00);
                """)
                # The client now reads prefactors directly; permissions remain SQL-controlled.
                with connect('synth_manager', USER_PASSWORD) as manager:
                    with self.assertRaises(pytds.Error): query(manager, 'SELECT id FROM dbo.meelano_prefactors')
                    with self.assertRaises(pytds.Error): query(manager, 'SELECT id FROM dbo.meelano_prefactor_items')
                execute(admin, 'GRANT SELECT ON OBJECT::dbo.meelano_prefactors TO synth_manager')
                execute(admin, 'GRANT SELECT ON OBJECT::dbo.meelano_prefactor_items TO synth_manager')
                env = os.environ.copy(); env['SYNTHETIC_SQL_PASSWORD'] = USER_PASSWORD
                result = subprocess.run(['java', '-cp', classpath, 'ir.meelano.salesmanager.DecisionJdbcSmoke'],
                                        env=env, text=True, capture_output=True, timeout=60)
                if result.returncode != 0:
                    self.fail('Synthetic jTDS smoke test failed:\n' + result.stdout + result.stderr)
                self.assertEqual(('needs_revision', False, 'اصلاح نمونه'), query(admin,
                    'SELECT status,ready_for_invoice,approval_reason FROM dbo.meelano_prefactors WHERE id=902')[0])
                self.assertEqual(1, query(admin, 'SELECT COUNT(*) FROM meelano_sales_manager.decision_audit WHERE prefactor_id=902')[0][0])
            finally:
                execute(admin, 'REVOKE SELECT ON OBJECT::dbo.meelano_prefactors FROM synth_manager')
                execute(admin, 'REVOKE SELECT ON OBJECT::dbo.meelano_prefactor_items FROM synth_manager')
                execute(admin, 'DELETE meelano_sales_manager.decision_audit WHERE prefactor_id=902')
                execute(admin, 'DELETE dbo.meelano_prefactor_items WHERE prefactor_id=902')
                execute(admin, 'DELETE dbo.meelano_prefactors WHERE id=902')

    def test_internal_helper_is_not_directly_granted(self):
        with connect('synth_manager', USER_PASSWORD) as manager:
            with self.assertRaises(pytds.Error):
                execute(manager, """DECLARE @h xml, @i xml, @f varbinary(32);
                    BEGIN TRANSACTION;
                    EXEC meelano_sales_manager.snapshot_prefactor_internal 901, @h OUTPUT, @i OUTPUT, @f OUTPUT;
                    ROLLBACK TRANSACTION;""")

    def test_changed_item_or_header_invalidates_review(self):
        with connect('synth_manager', USER_PASSWORD) as manager, connect('sa', SA_PASSWORD) as admin:
            fingerprint = self.review(manager)
            execute(admin, "UPDATE dbo.meelano_prefactor_items SET qty=2 WHERE id=901")
            with self.assertRaises(pytds.Error): self.decide(manager, uuid.uuid4(), fingerprint)
            fingerprint = self.review(manager)
            execute(admin, "UPDATE dbo.meelano_prefactors SET customer_name=N'changed' WHERE id=901")
            with self.assertRaises(pytds.Error): self.decide(manager, uuid.uuid4(), fingerprint)
            self.assertEqual('pending_approval', query(admin, 'SELECT status FROM dbo.meelano_prefactors WHERE id=901')[0][0])
            self.assertEqual(0, query(admin, 'SELECT COUNT(*) FROM meelano_sales_manager.decision_audit WHERE prefactor_id=901')[0][0])

    def test_invalid_note_status_and_unapproved_roles_are_denied(self):
        with connect('synth_manager', USER_PASSWORD) as manager, connect('synth_admin', USER_PASSWORD) as wrong, connect('sa', SA_PASSWORD) as admin:
            fingerprint = self.review(manager)
            for decision, note in (('rejected', ''), ('needs_revision', '   '), ('rejected', '\t\n\u00a0\u2003\u3000'), ('unknown', 'reason'), ('approved ', ''), ('approved', 'X' * 701)):
                with self.subTest(decision=decision, note_length=len(note)):
                    with self.assertRaises(pytds.Error): self.decide(manager, uuid.uuid4(), fingerprint, decision, note)
            with self.assertRaises(pytds.Error): self.review(wrong)
            with self.assertRaises(pytds.Error): self.decide(wrong, uuid.uuid4(), fingerprint)
            self.assertEqual(0, query(admin, 'SELECT COUNT(*) FROM meelano_sales_manager.decision_audit WHERE prefactor_id=901')[0][0])

    def test_concurrent_decisions_only_one_commits(self):
        with connect('synth_manager', USER_PASSWORD) as manager:
            fingerprint = self.review(manager)
        barrier = Barrier(2, timeout=10)
        def attempt(decision):
            with connect('synth_manager', USER_PASSWORD) as manager:
                barrier.wait()
                try:
                    self.decide(manager, uuid.uuid4(), fingerprint, decision, 'reviewed')
                    return True
                except pytds.Error:
                    return False
        with ThreadPoolExecutor(max_workers=2) as pool:
            outcomes = list(pool.map(attempt, ('approved', 'rejected')))
        self.assertEqual(1, sum(outcomes))
        with connect('sa', SA_PASSWORD) as admin:
            self.assertEqual(1, query(admin, 'SELECT COUNT(*) FROM meelano_sales_manager.decision_audit WHERE prefactor_id=901')[0][0])
            status, ready = query(admin, 'SELECT status,ready_for_invoice FROM dbo.meelano_prefactors WHERE id=901')[0]
            self.assertIn(status, ('approved', 'rejected')); self.assertEqual(status == 'approved', ready)


class ImmediateErrors(unittest.TextTestResult):
    def addError(self, test, err):
        super().addError(test, err)
        print(''.join(traceback.format_exception(*err)), file=sys.stderr, flush=True)


if __name__ == '__main__':
    prepare()
    unittest.main(verbosity=2, testRunner=unittest.TextTestRunner(verbosity=2, resultclass=ImmediateErrors))
