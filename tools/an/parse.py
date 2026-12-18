import re,collections
def load(c):
    ms=[];cur=None
    for l in open(f'/home/claude/an4/{c}.dis'):
        l=l.rstrip('\n')
        m=re.match(r'^  (?:(?:public|private|protected|static|final|synchronized|native) )*([\w<>$]+\(.*)$',l)
        if m and not l.strip().startswith('//') and ' : ' not in l:
            cur=[m.group(1),[]];ms.append(cur);continue
        if cur is not None:
            s=l.strip()
            if s and not s.startswith('//') and not s.startswith('FRAME') and not s.startswith('MAX') and not re.match(r'^L\d+$',s) and not s.startswith('LINENUMBER') and not s.startswith('LOCALVARIABLE'):
                cur[1].append(s)
    return ms
