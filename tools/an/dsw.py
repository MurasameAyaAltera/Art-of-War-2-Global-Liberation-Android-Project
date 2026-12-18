import sys,re
from parse import *
def compact(ins,i,n):
    out=[]
    for s in ins[i:i+n]:
        if s in('ALOAD 0',): continue
        s=re.sub(r'GETFIELD (\w+)\.(\w+) : .*',r'.\2',s)
        s=re.sub(r'(BIPUSH|SIPUSH|LDC) ','#',s)
        s=s.replace('ICONST_','#')
        out.append(s)
    return ' '.join(out)
for c in sys.argv[1].split(','):
  for name,ins in load(c):
    if len(sys.argv)>2 and not any(name.startswith(p) for p in sys.argv[2].split(';')): continue
    for i,s in enumerate(ins):
        if 'e.dS' in s or 'a.cg' in s or 'h.w :' in s:
            print(f'{c}.{name}#{i}:', compact(ins,i,16))
