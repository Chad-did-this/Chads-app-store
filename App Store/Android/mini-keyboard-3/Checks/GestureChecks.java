import com.sets.minikeyboard3.gesture.Gestures;
import com.sets.minikeyboard3.panels.AppSearch;
import java.util.Arrays;
import java.util.List;
public class GestureChecks {
    static void check(boolean b){if(!b)throw new AssertionError();}
    public static void main(String[] args){
        check(Gestures.taps(1)==Gestures.Action.NONE);
        check(Gestures.taps(2)==Gestures.Action.BAR);
        check(Gestures.taps(3)==Gestures.Action.NONE);
        check(Gestures.release(479,0,8)==Gestures.Action.NONE);
        check(Gestures.release(480,0,8)==Gestures.Action.MODES);
        check(Gestures.canDrag(0,20,8));
        check(!Gestures.canDrag(480,8,8));
        check(!Gestures.canDrag(10,0,8));
        check(Gestures.release(10,20,8)==Gestures.Action.DRAG);
        check(Gestures.canDrag(480,20,8));
        check(Gestures.release(480,20,8)==Gestures.Action.DRAG);
        List<String> apps=Arrays.asList("Play Store","My Files","YouTube","PayPal","Chrome","Yandex");
        List<String> expected=Arrays.asList("Yandex","YouTube","My Files","PayPal");
        check(AppSearch.matches(apps,"Y",s->s).equals(expected));
        check(AppSearch.matches(apps," y ",s->s).equals(expected));
        check(AppSearch.matches(apps,"yoU",s->s).equals(Arrays.asList("YouTube")));
        check(AppSearch.matches(apps,"ay",s->s).equals(Arrays.asList("PayPal","Play Store")));
        check(AppSearch.matches(apps,"Y",s->s).size()==4);
        check(AppSearch.matches(apps,"",s->s).isEmpty());
        check(AppSearch.matches(apps,"   ",s->s).isEmpty());
        check(AppSearch.matches(apps,"zzz",s->s).isEmpty());
        System.out.println("Gesture and app search ranking checks passed");
    }
}
