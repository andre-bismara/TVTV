import re
x = open("ui.xml", encoding="utf-8").read()
for m in re.finditer(r'text="([^"]*)"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', x):
    if m.group(1).strip().lower() in ("movies", "filmes"):
        a = [int(m.group(i)) for i in range(2, 6)]
        print((a[0] + a[2]) // 2, (a[1] + a[3]) // 2)
        break
