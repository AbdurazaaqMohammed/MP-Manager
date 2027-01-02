#!/bin/bash
# W-13 quality gate. exit != 0 -> do not commit.
cd /app/MP-Manager
rc=0
declare -A F=(
 [RootManager]=mp-core/src/main/java/io/github/abdurazaaqmohammed/privilege/internal/RootManager.java
 [SearchFragment]=mp-ui/src/main/java/io/github/abdurazaaqmohammed/ui/editor/dex/fragment/SearchFragment.java
 [MainActivity]=mp-ui/src/main/java/io/github/abdurazaaqmohammed/ui/main/MainActivity.java
 [DexEditorActivity]=mp-ui/src/main/java/io/github/abdurazaaqmohammed/ui/editor/dex/activity/DexEditorActivity.java
 [TextEditorActivity]=mp-ui/src/main/java/io/github/abdurazaaqmohammed/ui/editor/text/TextEditorActivity.java
 [SettingsController]=mp-ui/src/main/java/io/github/abdurazaaqmohammed/ui/files/SettingsController.java
 [SqliteViewerActivity]=mp-ui/src/main/java/io/github/abdurazaaqmohammed/ui/database/SqliteViewerActivity.java
 [SOEditorActivity]=mp-ui/src/main/java/io/github/abdurazaaqmohammed/ui/viewer/elf/SOEditorActivity.java
 [FunctionDetailActivity]=mp-ui/src/main/java/io/github/abdurazaaqmohammed/ui/viewer/elf/FunctionDetailActivity.java
 [UnifiedEditorFragment]=mp-ui/src/main/java/io/github/abdurazaaqmohammed/ui/editor/core/UnifiedEditorFragment.java
 [ApkOverlayTools]=mp-ui/src/main/java/io/github/abdurazaaqmohammed/ui/apk/ApkOverlayTools.java
 [FileSearchController]=mp-ui/src/main/java/io/github/abdurazaaqmohammed/ui/files/FileSearchController.java
 [FileOperationsHelper]=mp-ui/src/main/java/io/github/abdurazaaqmohammed/ui/main/FileOperationsHelper.java
)
while IFS='|' read -r name p0 brace note; do
  [[ $name == \#* || -z $name ]] && continue
  f=${F[$name]}
  d=$(python3 -c "s=open('$f').read(); print(s.count('{')-s.count('}'))")
  if [ "$d" != "$brace" ]; then echo "FAIL brace $name: got $d want $brace"; rc=1; fi
done < /app/MP-Manager/tools/w13-baselines.txt
grep -q 'record ZipRead\|class ZipRead' mp-ui/src/main/java/io/github/abdurazaaqmohammed/ui/main/ZipListingOps.java || { echo "FAIL pin ZipRead"; rc=1; }
grep -q 'class EditorTab' mp-ui/src/main/java/io/github/abdurazaaqmohammed/ui/editor/dex/activity/DexEditorActivity.java || { echo "FAIL pin DexEd EditorTab nested"; rc=1; }
grep -q 'class EditorTab' mp-ui/src/main/java/io/github/abdurazaaqmohammed/ui/editor/text/TextEditorActivity.java || { echo "FAIL pin TextEd EditorTab nested"; rc=1; }
grep -q 'MAX_TEXT_OPEN_BYTES' mp-ui/src/main/java/io/github/abdurazaaqmohammed/ui/editor/text/TextEditorActivity.java || { echo "FAIL pin MAX_TEXT_OPEN_BYTES"; rc=1; }
grep -q 'showBlobDialog' mp-ui/src/main/java/io/github/abdurazaaqmohammed/ui/database/SqliteViewerActivity.java || { echo "FAIL pin showBlobDialog"; rc=1; }
grep -q 'RowKeyRef' mp-ui/src/main/java/io/github/abdurazaaqmohammed/ui/database/SqliteViewerActivity.java || { echo "FAIL pin RowKeyRef"; rc=1; }
grep -q 'StringEntry' mp-ui/src/main/java/io/github/abdurazaaqmohammed/ui/viewer/elf/SOEditorActivity.java || { echo "FAIL pin StringEntry"; rc=1; }
grep -q 'MAX_AUTO_SIBLINGS' mp-ui/src/main/java/io/github/abdurazaaqmohammed/ui/editor/text/TextEditorActivity.java || { echo "FAIL pin MAX_AUTO_SIBLINGS"; rc=1; }
# satellite brace conservation: every satellite must be brace 0
for d in mp-ui/src/main/java/io/github/abdurazaaqmohammed/ui/main mp-ui/src/main/java/io/github/abdurazaaqmohammed/ui/editor/dex/activity mp-ui/src/main/java/io/github/abdurazaaqmohammed/ui/editor/text mp-ui/src/main/java/io/github/abdurazaaqmohammed/ui/files mp-ui/src/main/java/io/github/abdurazaaqmohammed/ui/database mp-ui/src/main/java/io/github/abdurazaaqmohammed/ui/viewer/elf mp-ui/src/main/java/io/github/abdurazaaqmohammed/ui/editor/core mp-ui/src/main/java/io/github/abdurazaaqmohammed/ui/apk mp-ui/src/main/java/io/github/abdurazaaqmohammed/ui/editor/dex/fragment mp-core/src/main/java/io/github/abdurazaaqmohammed/privilege/internal; do
  for s in "$d"/*[A-Z]*.java; do
    b=$(basename "$s" .java)
    case $b in MainActivity|DexEditorActivity|TextEditorActivity|SettingsController|SqliteViewerActivity|SOEditorActivity|FunctionDetailActivity|UnifiedEditorFragment|ApkOverlayTools|FileSearchController|FileOperationsHelper|SearchFragment|RootManager) continue;; esac
    d2=$(python3 -c "
import sys
s=open('$s').read(); st=[]; i=0; n=len(s)
while i<n:
    c=s[i]
    if c=='/' and i+1<n and s[i+1]=='/': i=s.find(chr(10),i); i=(i if i>=0 else n); continue
    if c=='/' and i+1<n and s[i+1]=='*':
        j=s.find('*/',i+2); i=(j+2 if j>=0 else n); continue
    if c=='\"':
        i+=1
        while i<n:
            if s[i]=='\\\\': i+=2; continue
            if s[i]=='\"': i+=1; break
            i+=1
        continue
    if c=='\'' :
        i+=1
        while i<n:
            if s[i]=='\\\\': i+=2; continue
            if s[i]=='\'': i+=1; break
            i+=1
        continue
    if c=='{': st.append(1)
    elif c=='}':
        if st and st[-1]: st.pop()
        else: print(-99); sys.exit()
    i+=1
print(0 if not st else 99)")
    [ "$d2" != "0" ] && { echo "FAIL sat brace $s: $d2"; rc=1; }
  done
done
[ $rc -eq 0 ] && echo "GUARD PASS (satellites included)" || echo "GUARD FAIL"
exit $rc
