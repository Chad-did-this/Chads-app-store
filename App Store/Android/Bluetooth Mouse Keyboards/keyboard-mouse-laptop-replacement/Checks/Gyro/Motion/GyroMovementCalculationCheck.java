import com.chad.laptopreplacement.motion.GyroAngularVelocityToCursorMovement;
import com.chad.laptopreplacement.motion.RotationVectorToAngularVelocity;

public final class GyroMovementCalculationCheck {
    private static void check(boolean condition) {
        if (!condition) throw new AssertionError("Motion check failed");
    }

    private static int[] move(GyroAngularVelocityToCursorMovement aim, double x, double y, double z, long t,
                              boolean top, boolean ix, boolean iy) {
        return aim.update(x,y,z,t,1000,0.01,top,ix,iy);
    }

    public static void main(String[] args) {
        GyroAngularVelocityToCursorMovement aim = new GyroAngularVelocityToCursorMovement();
        long t = 1_000_000_000L;
        check(move(aim,0,-1,0,t,false,false,false)[0]==0);
        check(move(aim,0,-1,0,t+10_000_000,false,false,false)[0]==10);
        check(move(aim,1,0,0,t+20_000_000,false,false,false)[1]==-10);
        check(move(aim,0,1,0,t+30_000_000,false,false,false)[0]==-10);
        check(move(aim,-1,0,0,t+40_000_000,false,false,false)[1]==10);
        check(move(aim,0,0,-1,t+50_000_000,true,false,false)[0]==10);
        check(move(aim,0,-1,0,t+60_000_000,false,true,false)[0]==-10);
        check(move(aim,1,0,0,t+70_000_000,false,false,true)[1]==10);
        check(move(aim,0,0.001,0,t+80_000_000,false,false,false)[0]==0);
        check(move(aim,0,1,0,t+500_000_000,false,false,false)[0]<0);
        check(move(aim,0,1,0,t+1_100_000_000,false,false,false)[0]==0);
        aim.reset();
        check(move(aim,0,1,0,t+1_110_000_000,false,false,false)[0]==0);
        int sum=0;
        for (int i=1;i<=100;i++) sum+=move(aim,0,-0.05,0,t+510_000_000+i*10_000_000L,false,false,false)[0];
        check(sum>=49 && sum<=50);
        RotationVectorToAngularVelocity rotation = new RotationVectorToAngularVelocity();
        double angle = 0.1;
        rotation.update(1,0,0,0,t);
        double[] rate = rotation.update(Math.cos(angle/2),0,0,Math.sin(angle/2),t+100_000_000);
        check(Math.abs(rate[2]-1)<1e-8);
        check(Math.abs(rate[0])+Math.abs(rate[1])<1e-8);
        double[] still = rotation.update(-Math.cos(angle/2),0,0,-Math.sin(angle/2),t+200_000_000);
        check(Math.abs(still[2])<1e-8);
        aim.reset();
        move(aim,0,0,0,t,true,false,false);
        check(move(aim,0,0,-1,t+10_000_000,true,false,false)[0]==10);
        check(move(aim,1,0,0,t+20_000_000,true,false,false)[1]==-10);
        System.out.println("Motion checks passed");
    }
}
