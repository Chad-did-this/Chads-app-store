import com.chad.usbterminal.terminal.TerminalBuffer;
import java.nio.charset.StandardCharsets;

public class TerminalBufferCheck {
    public static void main(String[] args) {
        TerminalBuffer buffer = new TerminalBuffer();
        byte[] value = "A€B".getBytes(StandardCharsets.UTF_8);
        if (!buffer.append(new byte[]{value[0], value[1]}).equals("A")) throw new AssertionError();
        if (!buffer.append(new byte[]{value[2], value[3], value[4]}).equals("A€B")) throw new AssertionError();
        if (!buffer.clear().equals("")) throw new AssertionError();
        if (buffer.appendText("x".repeat(100001)).length() != 100000) throw new AssertionError();
        System.out.println("TerminalBuffer checks passed");
    }
}
