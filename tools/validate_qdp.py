#!/usr/bin/env python3
"""Desktop preflight for the v1 QDP format. Uses only Python standard library."""
import sys,json,zipfile,re,math
from pathlib import Path
CATEGORIES=set('Rice & Noodles|Snacks|Chicken & Meat|Soups|Vegetarian|Drinks & Beverage|Burgers|Sides|Sandwiches|Smoothie|Ice Cream|Asian|Healthy|European|Sushi|African|Thai|Middle East|Soul Food/Black America|American|Indian|Dairy|Italian|Seafood|Breakfast|Main Course|Desserts|Starters|Salads|Bakery|Chinese|Fast Food|Mexican|Pizza'.split('|'))
ID=r'[A-Za-z0-9][A-Za-z0-9_-]{0,79}'
IMAGE=r'images/[A-Za-z0-9][A-Za-z0-9_.-]{0,150}\.(?i:jpg|jpeg|png|webp)'
TIME=r'(?:[01][0-9]|2[0-3]):[0-5][0-9]'
MODES={'auto','manual','default','disabled'}
def require(ok, message):
    if not ok: raise ValueError(message)
def validate(path):
    path=Path(path); names={}; notes=[]
    if zipfile.is_zipfile(path):
        with zipfile.ZipFile(path) as z:
            entries=z.infolist(); require(len(entries)<=1000,'Too many files')
            require(sum(e.file_size for e in entries)<=100_000_000,'Expanded ZIP too large')
            for e in entries:
                if e.is_dir(): require(e.filename=='images/','Invalid directory'); continue
                n=e.filename; require(n=='manifest.json' or re.fullmatch(IMAGE,n),'Invalid path: '+n)
                require(n not in names,'Duplicate ZIP entry: '+n)
                require(0<e.file_size<=(1_000_000 if n=='manifest.json' else 2_000_000),'Invalid file size: '+n)
                names[n]=z.read(e)
            require('manifest.json' in names,'Missing manifest.json'); data=json.loads(names['manifest.json'])
    else:
        require(path.stat().st_size<=1_000_000,'JSON too large');data=json.loads(path.read_text())
    require(data.get('schema_version')==1 and re.fullmatch(ID,data.get('job_id','')),'Invalid version or job_id')
    require(data.get('currency')=='NLE' and data.get('business_name'),'Missing business or invalid currency')
    def image(p):
        if not p:return
        require(re.fullmatch(IMAGE,p) and p in names,'Missing/invalid image: '+p)
    def number(v,label):
        require(type(v) in (int,float) and math.isfinite(v) and v>=0,'Invalid '+label)
    def defaults(d):
        t=d.get('availability');
        if t is not None:require(all(re.fullmatch(TIME,t.get(k,'')) for k in ('start','end')),'Invalid availability')
        if d.get('quantity') is not None:number(d['quantity'],'quantity');require(d['quantity']%1==0,'Quantity must be whole')
    def policies(p):require(all(m in MODES for m in p.values()),'Invalid policy')
    defaults(data.get('defaults',{}));policies(data.get('policies',{}))
    vendor=data.get('vendor',{});owner=vendor.get('owner',{});pay=vendor.get('payment',{})
    require(not set(owner)&{'password','confirm_password','pin','otp'},'Forbidden credentials in owner data')
    require(not set(pay)&{'pin','otp','password','account_number','routing_number','mobile_money_number'},'Enter payment credentials locally')
    if pay.get('method')=='Mobile Money':require(pay.get('provider')=='Q Money','Unsupported provider in captured UI')
    for p in vendor.get('branding',{}).values():image(p)
    seen=set();items=data['items'];require(isinstance(items,list) and len(items)<=500,'Invalid items')
    for i in items:
        k=i.get('id','');require(re.fullmatch(ID,k) and k not in seen and i.get('name'),'Missing/duplicate item ID or name');seen.add(k)
        c=i.get('category');require(not c or c in CATEGORIES,'Invalid category: '+str(c))
        if not c:notes.append(k+': category needs review')
        p=i.get('price');
        if p is None:notes.append(k+': price missing')
        else:number(p,'price')
        defaults(i);policies(i.get('policies',{}))
        d=i.get('discount')
        if d is not None:
            number(d.get('value'),'discount');require(d.get('type') in ('Percent','Amount'),'Invalid discount type');require(d['value']<=100 if d['type']=='Percent' else p is None or d['value']<=p,'Discount too large')
        for v in i.get('variations',[]):
            require(v.get('name') and v.get('type') in ('Single','Multiple') and type(v.get('required')) is bool and v.get('options'),'Invalid variation')
            for o in v['options']:require(o.get('name'),'Missing variation name');number(o.get('additional_price'),'additional price')
        im=i.get('images',{});image(im.get('thumbnail'))
        for p in im.get('gallery',[]):image(p)
    return len(items),notes
if __name__=='__main__':
    try:
        n,notes=validate(sys.argv[1]);print(f'VALID: {n} items');print('\n'.join(notes))
    except Exception as e:print('INVALID:',e);sys.exit(1)
