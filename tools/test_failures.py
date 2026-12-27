"""Print failed unit tests with their messages, from the last Gradle test run."""
import glob, xml.etree.ElementTree as ET
n = f = 0
for p in glob.glob('app/build/test-results/testDebugUnitTest/*.xml'):
    for c in ET.parse(p).getroot().iter('testcase'):
        n += 1
        for x in c.findall('failure'):
            f += 1
            at = [l.strip() for l in (x.text or '').split('\n') if 'com.trackrivals' in l][:3]
            print(f"{c.get('classname').split('.')[-1]}.{c.get('name')}: {(x.get('message') or '')[:700]}\n    {at}")
print(f'{n} tests, {f} failed')
