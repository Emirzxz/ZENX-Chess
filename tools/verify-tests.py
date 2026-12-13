"""Do not ship a build whose Android UI suite was not discovered or was skipped."""
from pathlib import Path
from xml.etree import ElementTree

for variant in ('Debug', 'Release'):
    directory = Path(f'app/build/test-results/test{variant}UnitTest')
    total = 0
    for suite in ('ChessTest', 'SandboxTest', 'SandboxUiTest'):
        report = directory / f'TEST-com.zenx.chess.{suite}.xml'
        tests = list(ElementTree.parse(report).iter('testcase'))
        if not tests or any(case.find(tag) is not None for case in tests for tag in ('skipped','failure','error')):
            raise SystemExit(f'::error::{variant} {suite} incomplete')
        if suite == 'SandboxUiTest' and len(tests) < 3:
            raise SystemExit('::error::Missing required Compose interaction coverage')
        total += len(tests)
        print(f'{variant}: {len(tests)} {suite} tests passed')
    print(f'::notice::{variant}: {total} tests passed including Compose interaction tests')
