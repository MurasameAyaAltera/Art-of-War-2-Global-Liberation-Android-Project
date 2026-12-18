import re,collections,json
from parse import *
def N(s): return re.sub(r'GETFIELD (\w+)\.(\w+) : .*',r'\1.\2',s)
res=collections.OrderedDict(); 
for c in ['e','h','a','zm','zd','zs','sted','k','vw']:
    for name,ins in load(c):
        for i,s in enumerate(ins):
            if s!='BIPUSH 50': continue
            nx=ins[i+1] if i+1<len(ins) else ''; nx2=ins[i+2] if i+2<len(ins) else ''
            p1=ins[i-1] if i>0 else ''; p2=ins[i-2] if i>1 else ''
            w=ins[max(0,i-8):i]; wn=' '.join(N(x) for x in w)
            cls='REVIEW'
            if nx=='IDIV' and p1=='ISUB' and p2=='ICONST_1': cls='IDIV_ID'
            elif nx=='IMUL' and nx2 in('ICONST_1','IF_ICMPGT','IF_ICMPLE','ISTORE 2','ISTORE 3') : cls='IMUL_TEAM'
            elif nx in('SALOAD','SASTORE','DUP2') and re.search(r'(e\.ev|h\.J) ',wn+' ') and not 'eC' in wn: cls='EV_IDX'
            elif nx=='IF_ICMPLT' or nx=='IF_ICMPGE' or nx=='IF_ICMPGT':
                if re.search(r'(a\.eM|h\.I) .*ICONST_[01] SALOAD$',wn) or re.search(r'a\.eM ',wn) : cls='CAP'
            res[f'{c}.{name}#{i}']=(cls,wn,nx,nx2)
cnt=collections.Counter(v[0] for v in res.values()); print(cnt)
json.dump(res,open('cls50.json','w'))
for k,v in res.items():
    if v[0]=='REVIEW': print(k,'|',v[1],'| 50 |',v[2],v[3])
