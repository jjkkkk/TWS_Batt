# 배터리 히스토리 0.9.5 · 개발자용 설명서

[운영자용](operator.md) · [유저용](user.md) · [상세 안내](../README.md)

## 개발 환경과 소스

JDK 17 이상, Android SDK Platform 35, Build Tools 35.0.0, zip을 준비한다. ANDROID_JAR와 BUILD_TOOLS를 지정하고 서명 정보는 저장소 밖에서 설정한다. `./build.sh`를 실행한다.

## 검증

dist의 APK 서명과 좌우 이어폰·케이스의 수신 시각, 재연결, 위젯 갱신을 검사한다. 전체 잔량과 개별 잔량을 구분한다.
