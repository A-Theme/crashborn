"""Print the shape of a JSON config: keys, types, and a sample, without dumping everything."""
import json,sys
def shape(v,d=0,maxd=5):
    p='  '*d
    if isinstance(v,dict):
        out=[]
        for k,x in list(v.items())[:60]:
            if isinstance(x,(dict,list)) and d<maxd: out.append(f'{p}{k}: {type(x).__name__}[{len(x)}]\n'+shape(x,d+1,maxd))
            else: out.append(f'{p}{k} = {json.dumps(x)[:110]}')
        return '\n'.join(out)
    if isinstance(v,list):
        if not v: return p+'[]'
        if all(not isinstance(x,(dict,list)) for x in v): return p+json.dumps(v)[:240]
        return f'{p}[0] of {len(v)}:\n'+shape(v[0],d+1,maxd)
    return p+json.dumps(v)[:110]
for f in sys.argv[1:]:
    print('=====',f.replace('\\','/').split('/config/')[-1]); print(shape(json.load(open(f,encoding='utf-8-sig'))))
