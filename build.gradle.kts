// 걸고(Gelgo) — 루트 빌드 스크립트
plugins {
    id("com.android.application") version "8.5.2" apply false
    id("org.jetbrains.kotlin.android") version "2.0.20" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.0.20" apply false
    id("org.jetbrains.kotlin.plugin.serialization") version "2.0.20" apply false
    // google-services.json 이 app/ 에 있을 때만 app 모듈에서 적용한다
    id("com.google.gms.google-services") version "4.4.2" apply false
}
