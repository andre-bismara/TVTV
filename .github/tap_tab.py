import re, sys
names = [n.lower() for n in sys.argv[1:]]
x = open("ui.xml", encoding="utf-8").read()
for node in re.findall(r"<node[^>]*>", x, flags=re.S):
    t = re.search(r'\btext="([^"]*)"', node)
    b = re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', node)
    if t and b and t.group(1).strip().lower() in names:
        a = [int(b.group(i)) for i in range(1, 5)]
        print((a[0] + a[2]) // 2, (a[1] + a[3]) // 2)
        break
