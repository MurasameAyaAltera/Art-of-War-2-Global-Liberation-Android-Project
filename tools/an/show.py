import sys
from parse import *
c,pat=sys.argv[1],sys.argv[2]
for name,ins in load(c):
    if name.startswith(pat):
        print('==',name)
        for i,s in enumerate(ins): print(i,s)
