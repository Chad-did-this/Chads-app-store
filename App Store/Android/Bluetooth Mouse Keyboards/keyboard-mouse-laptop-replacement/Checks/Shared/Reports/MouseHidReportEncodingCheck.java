import com.chad.laptopreplacement.reports.MouseHidReportEncoder;
import java.util.Arrays;
public class MouseHidReportEncodingCheck {
    public static void main(String[] args) {
        if (!Arrays.equals(MouseHidReportEncoder.encode(3, -200, 200, -1, false), new byte[]{3,-127,127,-1})) throw new AssertionError("report format");
        if (!Arrays.equals(MouseHidReportEncoder.encode(8, 1, -1, 5, true), new byte[]{0,1,-1})) throw new AssertionError("boot mode");
        if (!Arrays.equals(MouseHidReportEncoder.encode(0,0,0,0,false), new byte[4])) throw new AssertionError("release");
        if (!Arrays.equals(MouseHidReportEncoder.encodePan(200),new byte[]{127})) throw new AssertionError("Horizontal pan");
        System.out.println("PASS: mouse reports, clipping, boot mode and release");
    }
}
