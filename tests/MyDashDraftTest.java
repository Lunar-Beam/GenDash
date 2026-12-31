package one.gendash;

import java.util.ArrayDeque;

import one.gendash.MyDashDraft.Past;
import one.gendash.MyDashLayout.Preset;

/** Host-side replay of the value handed from one editor to the next. */
public final class MyDashDraftTest {
    public static void main(String[] args) {
        MyDashLayout saved = MyDashLayout.preset(Preset.DAILY);
        MyDashLayout edited = saved.remove(0);
        ArrayDeque<Past> undo = new ArrayDeque<>();
        MyDashDraft.remember(undo, saved, 3);
        MyDashDraft.remember(undo, edited, 1);
        MyDashDraft reset = new MyDashDraft(saved, MyDashLayout.EMPTY, -1, undo);
        undo.clear(); // A detached editor cannot change the suspended work.
        require(reset.layout.size() == 0 && reset.selected == -1, "Reset is a real draft");
        ArrayDeque<Past> restored = reset.copyHistory();
        Past first = restored.removeFirst();
        require(first.layout == edited && first.selected == 1, "Undo Reset");
        MyDashDraft again = new MyDashDraft(saved, first.layout, first.selected, restored);
        require(again.layout == edited && again.selected == 1, "selection survives a second interruption");
        Past last = again.copyHistory().removeFirst();
        require(last.layout == saved && last.selected == 3 && reset.copyHistory().size() == 2,
                "independent copies retain Undo order and selection");

        MyDashLayout[] states = new MyDashLayout[23];
        for (int i = 0; i < states.length; i++) {
            states[i] = MyDashLayout.preset(i % 2 == 0 ? Preset.TRACK : Preset.PIT_WALL);
            MyDashDraft.remember(undo, states[i], i % 2);
        }
        restored = new MyDashDraft(saved, edited, 0, undo).copyHistory();
        require(restored.size() == 20, "Undo remains bounded");
        for (int i = states.length - 1; i >= 3; i--) {
            last = restored.removeFirst();
            require(last.layout == states[i] && last.selected == i % 2, "Undo step " + i);
        }
        System.out.println("PASS: MyDashDraftTest");
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
