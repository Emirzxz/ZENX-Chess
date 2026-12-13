"""Surface the failing assertion and app call site in the Actions checks view."""
import pathlib
import xml.etree.ElementTree as ET

for path in pathlib.Path('app/build/test-results').glob('*/TEST-*.xml'):
    for case in ET.parse(path).iter('testcase'):
        for failure in case.findall('failure'):
            trace = (failure.text or '').splitlines()
            site = next((line.strip() for line in trace if 'com.zenx.chess.' in line), '')
            detail = ' '.join(trace[:10])[:1200]
            print(f"::error::{case.get('name')} {site}: {detail}")
