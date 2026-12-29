# Floating GUI API

일반 기계 화면 옆에 패널을 추가할 때는 `me.myogoo.myotus.api.client`의
`FloatingPanel`과 `FloatingPanels`를 사용한다. 이 API는 **물리 클라이언트 전용**이다.
AE2 화면, 모듈 카드, `WidgetContainer`, 가짜 서버 슬롯은 필요 없다. Myotus 자체의 AE2 의존성은 그대로다.

| 공개 타입 | 역할 |
| --- | --- |
| `FloatingPanel` | 패널 하나의 내용과 입력 콜백. 생성자는 고정 폭·높이 또는 `PanelPlacement`를 받는다. |
| `FloatingPanels` | 현재 화면에 `attach`, `get`, `remove`. 위치 초기화, 포인터 점유 여부(`covers`), 뷰어 영역(`exclusionAreas`) 조회. |
| `PanelRect` | GUI 좌표의 불변 직사각형. `right()`, `bottom()`은 포함하지 않는다. |
| `PanelPlacement` | 최초 및 대체 배치 정책. `fixed`, `greedy` 또는 직접 구현한다. |
| `PanelPlacement.Context` | `viewport`, `host`, `obstacles`, `allowOverlap`. `fits`로 유효성 검사, `freeSpaces`로 후보 영역 계산. |
| `PanelPlacement.Fit` | 빈 영역에 넣고 싶은 폭·높이와 점수. 점수가 클수록 우선한다. |

`@ApiStatus.Internal` 메서드는 로더 어댑터용이다. 애드온에서 렌더·입력 이벤트를 다시 전달하거나
화면마다 별도 Mixin을 작성할 필요가 없다.

## 일반 컨테이너에 부착

아래는 1.21.1의 **클라이언트 이벤트 구독 클래스**에서 호출하는 예제다. 인벤토리가 열린 것만으로
네트워크 접근을 허용하면 안 된다. RT가 실제 Part와 연결을 확인한 뒤, 클라이언트 스레드에서
현재 메뉴와 서버 응답의 메뉴 ID가 일치할 때만 부착한다.

```java
import java.util.List;
import java.util.Optional;
import me.myogoo.myotus.api.client.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;

final class MachineTerminalPanel extends FloatingPanel {
    static final String ID = "reverseterminal:network";

    static void show(AbstractContainerScreen<?> screen, String menuTypeId) {
        if (FloatingPanels.get(screen, ID).isPresent()) return;
        FloatingPanels.attach(screen, ID, new MachineTerminalPanel(menuTypeId));
    }

    MachineTerminalPanel(String menuTypeId) {
        super(grid());
        setPositionKey("reverseterminal", menuTypeId);
        setCollapsedSize(23, 14);
    }

    @Override
    protected void renderContent(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        PanelRect r = bounds();
        g.drawString(Minecraft.getInstance().font, "ME", r.x() + 6, r.y() + 7, 0xff404040, false);
        // RT가 관리하는 검색창, 정렬 버튼, 저장소 목록 등을 여기에 그린다.
    }

    @Override
    protected List<Component> tooltip(int mouseX, int mouseY) {
        return List.of(Component.literal("ME"));
    }

    // grid()는 다음 예제 참고
}
```

메뉴가 준비된 경우 `ScreenEvent.Init.Post`에서, 비동기 응답이 필요한 경우 해당 응답을 처리할 때
`MachineTerminalPanel.show(screen, "mekanism:enrichment_chamber")`를 호출한다.
화면이 교체된 뒤 늦게 도착한 `attach`는 `false`를 반환한다. 같은 화면에서 ID가 중복되거나
이미 부착한 인스턴스를 재등록하면 예외가 발생한다. 초기화 이벤트는 GUI Scale을 바꿔도 발생하므로
위의 `get` 검사를 유지한다. 연결이 끊기면 `FloatingPanels.remove(screen, MachineTerminalPanel.ID)`를
호출한다. 화면을 닫을 때는 자동 제거되며 `onRemoved()`에서 애드온의 구독 등을 해제할 수 있다.

1.20.1과 1.21.1은 `GuiGraphics`, 26.1.2는 `net.minecraft.client.gui.GuiGraphicsExtractor`를
쓴다. 26.1.2에서는 위 예제의 매개변수 타입을 바꾸고 `g.drawString(...)` 대신
`g.text(Minecraft.getInstance().font, "ME", r.x() + 6, r.y() + 7, 0xff404040, false)`를 사용한다.
마우스·키보드 콜백의 시그니처는 세 버전이 같다.

## 배치 정책

작은 고정 패널은 생성자에서 `super(90, 54)`로 충분하다. 아래는 RT의 현재 크기 계산을
위 예제의 `grid()`에 넣은 것이다. 픽셀 단위의 정책은 애드온이 결정하고, Myotus는 모든 빈
직사각형을 계산하고 가장 높은 점수의 후보를 고른다.

```java
private static PanelPlacement grid() {
    return PanelPlacement.greedy(4, 5, 2, space -> {
        int frameWidth = 22 + 17; // RT 툴바 + 테두리 및 스크롤바
        int columns = Math.min(9, (space.width() - frameWidth) / 18);
        int rows = Math.min(8, (space.height() - 27) / 18);
        if (columns < 3 || rows < 3) return Optional.empty();
        return Optional.of(new PanelPlacement.Fit(
                frameWidth + 18 * columns, 27 + 18 * rows, (long) columns * rows));
    });
}
```

이 예제에서 툴바 폭 22px는 `bounds()`에 이미 포함된다. RT의 기존 `toolbarHeight`처럼
툴바를 본체 아래까지 별도로 늘리면 그 부분은 입력 차단과 뷰어 제외 영역 밖에 놓인다.
툴바 높이를 `bounds().height()` 안으로 제한하고 남는 버튼은 스크롤하거나, 툴바까지
포함하는 높이를 `Fit`에 반환한다.

인자는 각각 화면 가장자리 여백, 본체와의 간격, 그 외 장애물과의 간격이다. 동점이면 왼쪽 →
오른쪽 → 위 → 아래를 우선한다. 그 다음으로 본체 기준 이동 거리, y, x 순이다. 본체 밖의 활성
슬롯, 보이는 `AbstractWidget`, 먼저 등록된 패널은 자동 배치 시 고려된다. 직접 그리는 기계 탭이나
별도 UI는 패널의 `obstacles()`에서 **절대 GUI 좌표**의 `List<PanelRect>`로 반환한다.
영역은 서로 겹칠 수 있으므로 전체 빈 면적을 구할 때 단순히 합산하지 않는다.

완전히 다른 정책은 람다로 지정할 수 있다. 예를 들어 본체 오른쪽 위만 허용하는 자동 배치:

```java
PanelPlacement rightOnly = context -> {
    var host = context.host();
    var candidate = new PanelRect(host.right() + 3, host.y(), 90, 54);
    return context.fits(candidate) ? Optional.of(candidate) : Optional.empty();
};
```

자동 배치 후보가 없으면 기본적으로 23×14 탭으로 접히고, 탭마저 들어갈 공간이 없으면 잠시 숨는다.
공간이 생기면 자동 재배치한다. `setCollapsed(true)`로 직접 접은 경우에는 탭 클릭이나
`setCollapsed(false)`로 펼친다. 콘텐츠 크기 변경 시 `setPlacement(...)`, 정책 내부 상태만
변경됐으면 `requestLayout()`을 호출한다. 배치 정책은 여러 번 호출될 수 있으므로 상태를 저장하거나
네트워크 요청을 보내지 않는다. 검색창·스크롤바 위치와 보이는 행 수는 `onLayout()`에서
`bounds()`를 기준으로 갱신한다.

## 위치, 접기, 충돌

- 부착 ID(`reverseterminal:network`)는 현재 화면 안에서 패널을 구분한다. 위치 키는 화면을 넘어
  사용자가 저장한 배치를 구분한다. `setPositionKey("reverseterminal", "thermal:machine_furnace")`
  는 `config/myotus-floating-positions.json`의 `reverseterminal/thermal:machine_furnace`에
  본체 좌측 상단을 원점으로 한 `[dx, dy]`를 저장한다. 서버 메뉴의 일회성 번호나 번역된 제목은
  사용하지 않는다. 같은 메뉴에 여러 패널이 있으면 키에 패널별 접미사를 붙인다.
- 실제로 드래그해 위치가 바뀐 경우에만 저장한다. 키가 없으면 해당 화면에서만 유지된다.
  창 크기·GUI Scale·본체 위치·장애물 변경 시 다시 검사하며 임시 대체 위치가 저장값을 덮어쓰지 않는다.
  고정·Greedy 전략은 복원 지점에서 여백 없이 다시 크기를 계산한다. 직접 만든 전략은
  `restore(context, x, y)`를 재정의해 복원 시의 별도 크기 정책을 지정할 수 있다.
- `panel.resetPosition()`은 해당 창을, `FloatingPanels.resetPosition(owner, key)`는 해당 키를
  초기화하고 관련 화면의 재배치를 요청한다. 패널이 닫혀 있어도 키로 초기화할 수 있다.
- 자동 배치는 본체와 다른 패널을 피한다. 수동 이동 시 패널끼리는 겹칠 수 있다.
  기본적으로 본체·장애물을 덮는 드롭은 허용하지 않는다. 의도적으로 원본 슬롯을 덮는 도구만
  `setAllowOverlap(true)`를 사용한다. 이 옵션은 유효성 검사 및 수동 위치 복원을 완화한다.
  기본 Greedy의 빈 공간 탐색은 그대로이고, 처음부터 본체를 덮으려면 직접 배치 정책을 지정한다.

## 렌더링과 입력

- 좌표는 실제 모니터 픽셀이 아닌 **GUI Scale 적용 후의 화면 절대 좌표**다. 본체 좌표를 다시 더하지 않는다.
  `bounds()`는 현재 패널 위치이며 이동 중에도 갱신된다. `renderBackground`, `renderContent`,
  `renderCollapsed`, `tooltip`을 필요에 맞게 구현한다. 기본 테두리는 `FloatingPanel.drawFrame`으로
  재사용할 수 있다. 콘텐츠는 직접 영역 안에 그린다. 뒤에 있는 패널은 호버 좌표 대신 화면 밖 좌표를 받는다.
- 왼쪽 버튼으로 상단 5px를 드래그한다. `dragHandleHeight()` 또는 `canStartDrag(x,y)`를
  재정의해 검색창·접기 버튼을 핸들에서 제외한다. 클릭한 패널이 맨 앞으로 올라온다.
  손잡이를 잡고 있는 동안에는 스냅이 잡혀도 패널을 GUI 좌표 기준 1px 위에 그린다.
  스냅 상태에서 놓으면 즉시 위치를 확정하고, 이동 애니메이션이 켜져 있으면 패널이
  120ms 동안 원래 높이로 내려오면서 그림자가 사라진다. 이 효과는 `bounds()`와 슬롯,
  저장 좌표에 영향을 주지 않으므로 애드온에서 별도로 보정할 필요가 없다.
  `myotus-client.toml`의 `snapPanelMovement`, `animatePanelMovement` 설정을 ATM과 공유하고
  Shift를 누르면 이동 중 스냅이 해제된다.
- 자체 헤더를 그리는 모드는 `FloatingPanel` 또는 `AbstractTerminalModuleWidget` 생성자에서
  `setHandleHighlightEnabled(false)`를 호출해 해당 인스턴스의 드래그 강조 표시를 끌 수 있다.
  기본값인 `true`로 되돌리면 다시 사용자의 Myotus 설정을 따른다. 다른 패널의 설정은 바뀌지 않는다.
- Myotus 설정 탭에서 **패널 드래그 강조 표시**를 끄면 상단 손잡이의 파란 줄과 배치할 수 없는
  위치의 빨간 테두리, 실제로 놓일 위치의 파란 미리보기가 함께 숨겨진다.
  `[terminalModules]`의 `highlightPanelHandle`은 기본값이 `true`이며, 드롭 위치 계산,
  패널 들림 효과와 스냅 정렬선은 설정과 관계없이 유지된다.
- 패널 내부는 클릭이 원본 GUI로 전파되지 않는다. `mouseDown`, `mouseDrag`, `mouseUp`,
  `mouseScroll`에 필요한 동작만 추가한다. 밖에서 놓아도 누른 패널이 릴리스를 받는다.
  누른 뒤 접히더라도 캡처된 버튼의 `mouseUp`이 정리용으로 올 수 있으므로 실제 액션은
  현재 상태와 경계를 확인한 뒤 처리한다. 패널이 제거된 경우에는 해제를 소비하되
  콜백은 호출하지 않는다. 원본 GUI에서 시작한 드래그의 정리 동작은 취소하지 않는다.
- `focusChanged`로 포커스를 갱신하고 포커스된 패널에서 `keyPressed`, `keyReleased`,
  `charTyped`를 구현한다. 처리한 키 입력과 문자에만 `true`를 반환한다. 처리한 키의 반복과
  릴리스는 처음 처리한 패널에 묶이며, 다른 패널이 포커스를 가져가도 원본 화면에 새지 않는다.
  검색 중 인벤토리 단축키가 작동하면 안 되는 경우 `charTyped`뿐 아니라 해당 `keyPressed`도 처리한다.
  26.1.2의 문자 이벤트에는 modifier 정보가 없어 `charTyped`의 두 번째 인자가 0이다.
- JEI·EMI·REI가 있으면 화면의 보이는 패널 영역을 자동 등록한다. 드래그와 이동 애니메이션 중에는
  목록이 매 프레임 재배치되지 않도록 시작 위치를 유지하고, 이동 종료 후 새 위치로 갱신한다.
  뷰어가 직접 `exclusionAreas`를 호출해도 레이아웃 계산을 다시 실행하지 않는다.

## Terminal Module API와의 관계

기존 `MyotusAPI.Client.registerTerminalModule()`, `AbstractTerminalModuleWidget` 및
`AbstractSlotTerminalModuleWidget`은 AE2의 상대 좌표, 모듈 카드, 서버 슬롯, 기존 위치 저장소
(`myotus-module-positions.json` 또는 애드온 제공 저장소)를 유지한다. 일반 패널과 드래그,
스냅, 애니메이션, 미리보기 및 프레임 렌더링 구현을 공유한다. 기존 모듈을 다시 등록하지 않는다.

RT가 담당할 부분은 Part 검색·접근 권한·ME 연결 및 동기화, 검색·정렬, 입출력·자동 제작 요청,
기계별 특수 탭 수집, 터미널 내부 렌더링이다. Myotus는 화면과 패널의 수명 및 상호작용만 관리한다.
`FloatingPanel`은 클라이언트 UI일 뿐이다. 클릭 입력으로 아이템을 바꾸기 전에 서버가 메뉴와
네트워크 연결, 대상, 수량과 접근 권한을 다시 검증해야 한다.
