"""Exercise the running SmartMigrate API against the bundled Smart Postal fixture."""

import argparse
import io
import json
from pathlib import Path
import time
import urllib.request
import uuid
import zipfile

ROOT = Path(__file__).resolve().parents[1]


def archive_demo():
    demo = ROOT / 'demo' / 'smart-postal-demo'
    buffer = io.BytesIO()
    with zipfile.ZipFile(buffer, 'w', zipfile.ZIP_DEFLATED) as archive:
        archive.write(demo / 'pom.xml', 'pom.xml')
        for file in sorted((demo / 'src').rglob('*.java')):
            archive.write(file, file.relative_to(demo).as_posix())
    return buffer.getvalue()


def request(url, method='GET', payload=None, content_type=None):
    headers = {'Content-Type': content_type} if content_type else {}
    with urllib.request.urlopen(urllib.request.Request(url, payload, headers, method=method), timeout=30) as response:
        return response.read()


def migrate(base):
    marker = uuid.uuid4().hex
    body = (
        f'--{marker}\r\nContent-Disposition: form-data; name="file"; filename="smart-postal-demo.zip"\r\n'
        'Content-Type: application/zip\r\n\r\n'
    ).encode() + archive_demo() + f'\r\n--{marker}--\r\n'.encode()
    projects = base.rstrip('/') + '/api/projects'
    project = json.loads(request(projects + '/upload', 'POST', body, f'multipart/form-data; boundary={marker}'))
    project_url = projects + '/' + project['id']

    def post(path):
        return json.loads(request(project_url + path, 'POST'))

    def wait(expected, seconds):
        deadline = time.monotonic() + seconds
        while time.monotonic() < deadline:
            job = json.loads(request(project_url + '/transformation'))
            if job['status'] == expected:
                return job
            if job['status'] == 'FAILED':
                raise RuntimeError(job)
            time.sleep(1)
        raise TimeoutError(expected)

    analysis = post('/analyze')
    assert len(analysis['components']) == 8, analysis
    plan = post('/decomposition')
    assert [g['name'] for g in plan['groups']] == ['billing-service', 'shipment-service'], plan
    assert post('/decomposition/validate')['approved']
    post('/transform')
    result = wait('GENERATED', 30)
    assert any(n.startswith('REST |') for n in result['notes']), result
    post('/validate')
    wait('VALIDATED', 260)
    report = json.loads(request(project_url + '/report'))
    payload = request(project_url + '/download')
    with zipfile.ZipFile(io.BytesIO(payload)) as archive:
        assert 'services/billing-service/pom.xml' in archive.namelist()
        assert 'services/shipment-service/pom.xml' in archive.namelist()
        assert json.loads(archive.read('rapport-migration.json')) == report
    return payload, report


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--url', default='http://127.0.0.1:8080')
    parser.add_argument('--output', type=Path)
    parser.add_argument('--allow-unavailable', action='store_true', help='Verify the API and export if Docker is unavailable.')
    args = parser.parse_args()
    payload, report = migrate(args.url)
    if args.output:
        args.output.write_bytes(payload)
    print(json.dumps(report, ensure_ascii=True, indent=2))
    acceptable = {'PASSED', 'UNAVAILABLE'} if args.allow_unavailable else {'PASSED'}
    if len(report['builds']) != 2 or any(build['status'] not in acceptable for build in report['builds']):
        raise SystemExit(1)


if __name__ == '__main__':
    main()
