"""Offline structural regression tests. These do not execute or authorize SQL."""
import unittest
from check_reference_schema import check


def schema():
    tables = {
        'Roles': ['id', 'name'],
        'visitors': ['vis_rdf', 'vis_name', 'active'],
        'MasirDay': ['ID', 'Date_', 'VisRdf', 'MasirRdf', 'CityRdf', 'RegionRdf', 'QuarterID'],
        'masir': ['rdf_masir', 'name'],
        'vis_goals': ['rdf', 'vis_rdf', 'baze_rdf', 'mab', 'ted', 'Active', 'CustomerGroupRdf', 'KalaGroupRdf', 'InventoryID', 'ProvinceID', 'CityID', 'RegionID', 'PathID', 'SysID', 'QuarterID'],
        'CUSTOMERS': ['SHMO', 'MONAME', 'code', 'active'],
        'meelano_customer_requests': ['id', 'visitor_username', 'visitor_name', 'customer_name', 'status', 'created_at'],
        'meelano_visit_results': ['id', 'visitor_username', 'customer_name', 'result', 'created_at', 'lat', 'lng'],
        'meelano_day_reports': ['id', 'visitor_username', 'visitor_id', 'report_text', 'created_at'],
        'meelano_chat_messages': ['id', 'sender', 'display_name', 'kind', 'body', 'created_at', 'pinned', 'deleted', 'scheduled_at'],
        'sys_users': ['user_id', 'role_id', 'active', 'IsLocked'],
        'meelano_prefactors': ['id', 'visitor_username', 'visitor_id', 'customer_name', 'customer_code', 'grand_total', 'status', 'created_at', 'approval_reason'],
        'meelano_prefactor_items': ['id', 'prefactor_id', 'product_code', 'product_name', 'unit', 'qty', 'price', 'amount'],
    }
    return '\n'.join('CREATE TABLE [dbo].[' + table + '](\n' +
                     ',\n'.join('    [' + col + '] [int] NULL' for col in columns) +
                     '\n) ON [PRIMARY]\nGO' for table, columns in tables.items())


class ReferenceSchemaTests(unittest.TestCase):
    def test_complete_schema(self):
        self.assertEqual([], check(schema()))

    def test_missing_role_table_is_not_accepted(self):
        self.assertIn('Roles: table not found', check(schema().replace('[dbo].[Roles]', '[dbo].[OtherRoles]')))

    def test_missing_active_flag_is_not_accepted(self):
        self.assertIn('sys_users.active: column not found', check(schema().replace('[active] [int]', '[old_active] [int]')))

    def test_missing_item_reference_is_not_accepted(self):
        self.assertIn('meelano_prefactor_items.prefactor_id: column not found', check(schema().replace('[prefactor_id] [int]', '[old_id] [int]')))

    def test_missing_visitor_name_is_not_accepted(self):
        self.assertIn('visitors.vis_name: column not found', check(schema().replace('[vis_name] [int]', '[old_name] [int]')))

    def test_missing_customer_name_is_not_accepted(self):
        self.assertIn('CUSTOMERS.MONAME: column not found', check(schema().replace('[MONAME] [int]', '[old_name] [int]')))

    def test_missing_customer_request_table_is_not_accepted(self):
        self.assertIn('meelano_customer_requests: table not found', check(schema().replace('[dbo].[meelano_customer_requests]', '[dbo].[other_requests]')))

    def test_missing_product_code_is_not_accepted(self):
        self.assertIn('meelano_prefactor_items.product_code: column not found', check(schema().replace('[product_code] [int]', '[old_code] [int]')))

    def test_missing_visit_result_is_not_accepted(self):
        self.assertIn('meelano_visit_results.result: column not found', check(schema().replace('[result] [int]', '[old_result] [int]')))

    def test_missing_visit_coordinates_are_not_accepted(self):
        self.assertIn('meelano_visit_results.lat: column not found', check(schema().replace('[lat] [int]', '[old_lat] [int]')))
        self.assertIn('meelano_visit_results.lng: column not found', check(schema().replace('[lng] [int]', '[old_lng] [int]')))

    def test_missing_goal_scope_is_not_accepted(self):
        self.assertIn('vis_goals.PathID: column not found', check(schema().replace('[PathID] [int]', '[old_path] [int]')))

    def test_missing_route_date_is_not_accepted(self):
        self.assertIn('MasirDay.Date_: column not found', check(schema().replace('[Date_] [int]', '[old_date] [int]')))

    def test_missing_daily_report_text_is_not_accepted(self):
        self.assertIn('meelano_day_reports.report_text: column not found', check(schema().replace('[report_text] [int]', '[old_text] [int]')))

    def test_missing_deleted_flag_is_not_accepted(self):
        self.assertIn('meelano_chat_messages.deleted: column not found', check(schema().replace('[deleted] [int]', '[old_deleted] [int]')))

    def test_missing_schedule_is_not_accepted(self):
        self.assertIn('meelano_chat_messages.scheduled_at: column not found', check(schema().replace('[scheduled_at] [int]', '[old_schedule] [int]')))

    def test_column_names_are_case_insensitive(self):
        self.assertEqual([], check(schema().upper()))


if __name__ == '__main__':
    unittest.main()
