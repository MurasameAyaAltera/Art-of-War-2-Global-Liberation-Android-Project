import sys,re,collections
from parse import *
def norm(s):
    s=re.sub(r'GETFIELD (\w+)\.(\w+) : .*',r'\1.\2',s); s=re.sub(r'GETSTATIC (\w+)\.(\w+) : .*',r'\1.\2',s);s=re.sub(r'(BIPUSH|SIPUSH) ','#',s); s=re.sub(r'ILOAD (\d+)',r'i\1',s); s=s.replace('ICONST_','#').replace('ALOAD 0','this').replace('ALOAD','a').replace('INVOKE','').replace('INVOKEVIRTUAL ','')
    return s
want=sys.argv[1]; val=sys.argv[2] if len(sys.argv)>2 else '50'
b=int(sys.argv[3]) if len(sys.argv)>3 else 5
res=collections.defaultdict(list)
for c in ['e','h','a','zm','zd','zs','sted','k','vw']:
    for name,ins in load(c):
        for i,s in enumerate(ins):
            if s in ('BIPUSH '+val,'SIPUSH '+val) and i+1<len(ins) and ins[i+1].split()[0]==want:
                pre=' '.join(norm(x) for x in ins[max(0,i-b):i]); post=' '.join(norm(x) for x in ins[i+1:i+3])
                res[(pre,post)].append(f'{c}.{name}#{i}')
for (pre,post),v in sorted(res.items(), key=lambda x:-len(x[1])):
    print(len(v), '|', pre,'| 50 |',post,'|', ' '.join(v[:3]))
