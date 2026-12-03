package com.networkintelligence.app.map.ui;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.View;
import android.widget.LinearLayout;
import java.util.ArrayList;
import java.util.List;
import com.networkintelligence.app.shared.ui.PageView;
import static com.networkintelligence.app.shared.ui.PageView.*;
import com.networkintelligence.app.networkconfiguration.connection.WifiSnapshot;
import com.networkintelligence.app.networkconfiguration.subnet.NetworkScope;
import com.networkintelligence.app.devices.model.Device;

public final class MapPage {
    public static void render(PageView view, WifiSnapshot snapshot, List<Device> devices, Runnable scanButton) {
        view.section("Logical network map", "Gateway and phone come from Android configuration. Other nodes are responding endpoints. Lines represent shared local network membership, not physical links or tracked locations.");
        if (snapshot.own >= 0) {
            NetworkMap map = new NetworkMap(view, snapshot, devices); view.add(map,new LinearLayout.LayoutParams(-1,view.dp(Math.max(240, 110 + ((devices.size()+3)/2)*65))));
        }
        scanButton.run();
    }

    private static final class NetworkMap extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final PageView view;
        private final WifiSnapshot snapshot;
        private final List<Device> devices;
        NetworkMap(PageView view, WifiSnapshot snapshot, List<Device> devices) { super(view.context()); this.view=view; this.snapshot=snapshot; this.devices=new ArrayList<>(devices); setBackground(view.background(PANEL)); setContentDescription("Logical network map. See Devices for text equivalent."); }
        @Override protected void onDraw(Canvas c) {
            super.onDraw(c); if (snapshot == null) return; float center = getWidth()/2f; float hubY = view.dp(40); node(c,center,hubY,"Gateway",snapshot.gateway);
            ArrayList<String[]> nodes = new ArrayList<>(); nodes.add(new String[]{"This phone",NetworkScope.format(snapshot.own)});
            for (Device d : devices) if (!d.ip.equals(snapshot.gateway)) nodes.add(new String[]{"Endpoint",d.ip});
            for (int i=0;i<nodes.size();i++) { float x = i%2==0 ? getWidth()*.25f : getWidth()*.75f; float y=view.dp(105+(i/2)*65); paint.setColor(0xff496477); paint.setStrokeWidth(view.dp(1)); c.drawLine(center,hubY+view.dp(15),x,y-view.dp(15),paint); }
            for (int i=0;i<nodes.size();i++) node(c,i%2==0 ? getWidth()*.25f : getWidth()*.75f,view.dp(105+(i/2)*65),nodes.get(i)[0],nodes.get(i)[1]);
        }
        private void node(Canvas c,float x,float y,String name,String ip) { paint.setColor(BG); c.drawRoundRect(x-view.dp(69),y-view.dp(20),x+view.dp(69),y+view.dp(23),view.dp(8),view.dp(8),paint); paint.setTextAlign(Paint.Align.CENTER); paint.setTextSize(view.dp(12)); paint.setColor(MINT); c.drawText(name,x,y-view.dp(3),paint); paint.setColor(INK); paint.setTextSize(view.dp(11)); c.drawText(ip,x,y+view.dp(13),paint); }
    }

}
