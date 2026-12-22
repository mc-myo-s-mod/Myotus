---
navigation:
  parent: index.md
  title: 터미널 설정
  icon: myotus_upgrade_card
  position: 10
categories:
  - myotus features
---

# 터미널 설정

Myotus는 AE2 `터미널 설정`에 간단한 설정을 할 수 있는 탭을 추가합니다.
또한 Myotus와 관련된 모드들의 설정을 여기서 다룰 수 있습니다. 
<FloatingImage  src="../assets/myotus_tab.png" align="right"/>

## 옵션

<Translate key="gui.myotus.checkbox.show_upgrade_panel_button" bold="true" />는 터미널 툴바에 Myotus 터미널 업그레이드 패널을 여는 버튼을 표시할지 정합니다.

Minecraft 1.21.1과 26.1.2에서는 <Translate key="gui.myotus.checkbox.show_view_cell_slots" bold="true" /> 설정으로 터미널 업그레이드 패널의 두 번째 열에 AE2 View Cell 슬롯을 표시하거나 숨길 수 있습니다.
패널은 터미널의 표시 행 수에 맞춰 최대 5행까지 보여 줍니다. 나머지 슬롯은 스크롤해서 확인할 수 있습니다. 한쪽 열이 마지막 슬롯에 도달하면 그 열은 고정되고 다른 열만 계속 스크롤됩니다.

Minecraft 1.20.1에서는 AE2가 View Cell 슬롯을 직접 관리하므로 이 설정이 비활성화됩니다.


## 키 설정
이 페이지에서 설정한 키 설정들은 설정의 키설정과 동기화가 됩니다.  
기본적으로 터미널 키 설정 들은 터미널이 열려 있을때만 작도합니다.
## 터미널 설정 열기

키: <KeyBind id="key.myotus.open.terminal_setting" />

Myotus 탭이 포함된 터미널 설정 화면을 엽니다.

## 터미널 업그레이드 패널 전환

키: <KeyBind id="key.myotus.toggle.upgrade_terminal_panel" />

터미널 화면에서 Myotus 터미널 업그레이드 패널을 열거나 닫습니다.
