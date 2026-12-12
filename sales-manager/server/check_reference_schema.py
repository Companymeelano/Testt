#!/usr/bin/env python3
"""Check required table/column declarations in an offline SQL Server schema script.
This checks structure only, not data, permissions, deployments, or SQL execution.
"""
import re
import sys
from pathlib import Path

REQUIRED = {
    'Roles': {'id', 'name'},
    'visitors': {'vis_rdf', 'vis_name', 'active'},
    'MasirDay': {'ID', 'Date_', 'VisRdf', 'MasirRdf', 'CityRdf', 'RegionRdf', 'QuarterID'},
    'masir': {'rdf_masir', 'name'},
    'vis_goals': {'rdf', 'vis_rdf', 'baze_rdf', 'mab', 'ted', 'Active', 'CustomerGroupRdf', 'KalaGroupRdf', 'InventoryID', 'ProvinceID', 'CityID', 'RegionID', 'PathID', 'SysID', 'QuarterID'},
    'CUSTOMERS': {'SHMO', 'MONAME', 'code', 'active'},
    'meelano_customer_requests': {'id', 'visitor_username', 'visitor_name', 'customer_name', 'status', 'created_at'},
    'meelano_visit_results': {'id', 'visitor_username', 'customer_name', 'result', 'created_at', 'lat', 'lng'},
    'meelano_day_reports': {'id', 'visitor_username', 'visitor_id', 'report_text', 'created_at'},
    'meelano_chat_messages': {'id', 'sender', 'display_name', 'kind', 'body', 'created_at', 'pinned', 'deleted', 'scheduled_at'},
    'sys_users': {'user_id', 'role_id', 'active', 'IsLocked'},
    'meelano_prefactors': {'id', 'visitor_username', 'visitor_id', 'customer_name', 'customer_code', 'grand_total', 'status', 'created_at', 'approval_reason'},
    'meelano_prefactor_items': {'id', 'prefactor_id', 'product_code', 'product_name', 'unit', 'qty', 'price', 'amount'},
}

def check(text):
    errors = []
    for table, columns in REQUIRED.items():
        pattern = r'CREATE\s+TABLE\s+\[dbo\]\.\[' + re.escape(table) + r'\]\s*\((.*?)(?=\r?\n\)\s*(?:ON\s+\[|\r?$))'
        match = re.search(pattern, text, re.IGNORECASE | re.DOTALL | re.MULTILINE)
        if not match:
            errors.append(table + ': table not found')
            continue
        found = {c.lower() for c in re.findall(r'^\s*\[([^\]]+)\]\s+\[', match.group(1), re.MULTILINE)}
        errors.extend(table + '.' + col + ': column not found' for col in sorted(columns) if col.lower() not in found)
    return errors

if __name__ == '__main__':
    if len(sys.argv) != 2:
        sys.exit('Usage: check_reference_schema.py path/to/schema.sql')
    data = Path(sys.argv[1]).read_bytes()
    encoding = 'utf-16' if data.startswith((b'\xff\xfe', b'\xfe\xff')) else 'utf-8-sig'
    errors = check(data.decode(encoding, errors='replace'))
    if errors:
        print('\n'.join(errors)); sys.exit(1)
    print('Required table and column declarations found. SQL execution and actual role mapping were not verified.')
