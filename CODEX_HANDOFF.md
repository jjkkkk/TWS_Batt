# 배터리 히스토리 인수인계

- 프로젝트는 [jjkkkk/TWS_Batt](https://github.com/jjkkkk/TWS_Batt) main에서 관리한다. Android 12 이상, Java, SDK 35, Build Tools 35.0.0, JDK 17 이상을 사용한다. 빌드는 README.md와 build.sh를 참조한다. 기존 서명키는 저장소 밖에서 관리한다.
- 현재 [v0.9.5](https://github.com/jjkkkk/TWS_Batt/releases/tag/v0.9.5)는 사전 릴리스로 게시됐다. 버전 코드 16, 패키지 dev.budlog. 기존 APK는 releases/에 있다. 이번 문서 정비에는 앱 변경이 없다.
- 주요 기능은 최대 6대 등록, 부품별 마지막 유효 잔량 보관, 위젯별 설정, 사진과 아이콘, 7일·30일 그래프, 알림과 로그 내보내기다.
- src/dev/budlog/에서 Home은 화면, Widget은 위젯, CaseIcon은 아이콘, Monitor와 DirectAir는 연결, Reading은 패킷과 시간 처리, Store와 History는 기록·알림, Diagnostics는 로그, Boot는 재시작을 담당한다. 리소스는 res/, 테스트는 tests/에 있다.
- v0.9.5에서 위젯 상단에 케이스 시간만 남기고 게이지와 숫자를 묶었다. [변경 내역](CHANGELOG.md)을 참조한다.
- 마지막 빌드에서 ReadingCheck의 패킷·색상·시간 검사와 APK 서명 검증을 통과했다. v0.9.4와 서명이 일치했다. One UI 배치 및 블루투스 실기기 검증은 [오류 및 제한 사항](BUGS.md)을 참조한다.
- 유지할 동작은 연결 해제 후 기록 보존, C·L·R 순서, 20% 이하 빨강, 50% 이하 노랑, 나머지 초록이다. 위젯은 케이스 기록이 없거나 1시간 이내이면 시간을 숨기고 24시간부터 일 단위로 표시한다. 앱 상세 화면은 부품별 시간을 유지한다. 타 앱 알림 접근은 사용하지 않는다.
- [제작 예정 목록](ROADMAP.md)에 미승인 신규 기능은 없다. 다음 작업은 최신 GitHub 상태와 사용자 요청을 대조하는 것이다. 현재 소스 변경 승인은 없다. 제작 명세와 확인 절차는 [작업 지침](AGENTS.md)을 따른다.
