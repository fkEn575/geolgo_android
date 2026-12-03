#!/usr/bin/env bash
# 프로젝트 루트에서 실행: com.gelgo -> com.geolgo (패키지명만 변경)
set -e
for d in app/src/main/java/com/gelgo app/src/test/java/com/gelgo; do
  [ -d "$d" ] && git mv "$d" "${d%gelgo}geolgo"
done
grep -rIl "com[./]gelgo" . --exclude-dir=.git --exclude-dir=build | xargs sed -i 's#com\.gelgo#com.geolgo#g; s#com/gelgo#com/geolgo#g'
echo done
