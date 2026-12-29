import json, tempfile, zipfile, copy
from pathlib import Path
from validate_qdp import validate
root=Path(__file__).resolve().parents[1]
base=json.loads((root/'examples/manifest.json').read_text())
with tempfile.TemporaryDirectory() as d:
    d=Path(d); p=d/'input.json'; p.write_text(json.dumps(base)); assert validate(p)[0]==3
    def rejects(mut):
        x=copy.deepcopy(base);mut(x);p.write_text(json.dumps(x))
        try:validate(p)
        except (ValueError,KeyError,TypeError):return
        raise AssertionError('Invalid file accepted')
    rejects(lambda x:x.update(job_id='../escape'))
    rejects(lambda x:x['items'][0].update(price=-10))
    rejects(lambda x:x['items'][0].update(category='Fake category'))
    rejects(lambda x:x['vendor'].update(owner={'password':'dummy'}))
    rejects(lambda x:x['defaults'].update(availability={'start':'25:00','end':'21:00'}))
    rejects(lambda x:x['items'][0].update(images={'thumbnail':'images/missing.jpg'}))
    rejects(lambda x:x['items'][1].update(id=x['items'][0]['id']))
    z=d/'malicious.zip'
    with zipfile.ZipFile(z,'w') as f:f.writestr('manifest.json',json.dumps(base));f.writestr('../escape.txt','test')
    try:validate(z)
    except ValueError:pass
    else:raise AssertionError('ZIP traversal accepted')
print('PASS: valid example plus 8 negative preflight checks')
