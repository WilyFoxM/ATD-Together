// After building, run: java -cp build/classes/java/main tests/ToastStackTest.java
import com.diskree.achievetodo.client.render.ToastStack;
import java.util.ArrayList;
import java.util.List;

class ToastStackTest {
    static final class Card implements ToastStack.Row {
        final int height;
        int y;
        Card(int height) { this.height = height; }
        public int together$height() { return height; }
        public void together$position(int y) { this.y = y; }
    }

    static void expect(long actual, long expected) {
        if (actual != expected) throw new AssertionError(actual + " != " + expected);
    }

    public static void main(String[] args) {
        var invite = new Card(32);
        var vanilla = new Card(64);
        var unlock = new Card(32);
        var rows = new ArrayList<>(List.of(invite, vanilla, unlock));
        ToastStack.layout(rows, 4, 240);
        expect(unlock.y, 4);
        expect(vanilla.y, 41);
        expect(invite.y, 110);
        rows.remove(vanilla);
        ToastStack.layout(rows, 4, 240);
        expect(invite.y, 41);
        rows.remove(invite);
        ToastStack.layout(rows, 4, 240);
        expect(unlock.y, 4);

        var timing = new ToastStack.Timing();
        expect(timing.duration(1000, 1), 2800);
        expect(timing.duration(1000, 1), 3150);
        expect(timing.duration(1000, 1), 3500);
        expect(timing.duration(2500, 1), 2800);
        expect(timing.duration(5000, 2), 5600);
        timing.reset();
        expect(timing.duration(5000, 1), 2800);
        System.out.println("PASS newest first, gap removal, independent and staggered expirations");
    }
}
