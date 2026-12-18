import sys
from parse import *
c,sig,idx=sys.argv[1],sys.argv[2],int(sys.argv[3]); b=int(sys.argv[4]) if len(sys.argv)>4 else 14; a=int(sys.argv[5]) if len(sys.argv)>5 else 10
for name,ins in load(c):
    if name==sig or name.startswith(sig):
        print('==',c,name,idx)
        print(' | '.join(f'{i}:{ins[i]}' for i in range(max(0,idx-b),min(len(ins),idx+a))))
