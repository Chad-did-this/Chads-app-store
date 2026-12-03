package com.networkintelligence.app.screens.networkmap;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.View;

import com.networkintelligence.app.devicediscovery.DiscoveredDevice;
import com.networkintelligence.app.devicediscovery.Ipv4ScanScope;
import com.networkintelligence.app.screens.components.AppViews;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public final class NetworkMapView extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final List<String> endpointAddresses = new ArrayList<>();
    private final String gatewayAddress;


    public NetworkMapView(Context context) {
        this(context, -1, "Unavailable", Collections.emptyList());
    }


    public NetworkMapView(Context context, long ownAddress, String gateway, List<DiscoveredDevice> devices) {
        super(context);
        gatewayAddress = gateway;
        endpointAddresses.add(ownAddress >= 0 ? Ipv4ScanScope.format(ownAddress) : "Unavailable");

        for (DiscoveredDevice device : devices) {
            if (!device.ipAddress.equals(gateway)) {
                endpointAddresses.add(device.ipAddress);
            }
        }

        setBackgroundColor(AppViews.PANEL);
        setContentDescription("Logical network map. See the Devices page for the text equivalent.");
    }


    public int requiredHeight() {
        int rows = (endpointAddresses.size() + 1) / 2;
        return dp(Math.max(240, 130 + rows * 70));
    }


    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float centerX = getWidth() / 2f;
        float gatewayY = dp(40);
        paint.setColor(0xff496477);
        paint.setStrokeWidth(dp(1));

        for (int index = 0; index < endpointAddresses.size(); index++) {
            canvas.drawLine(centerX, gatewayY + dp(15), nodeX(index), nodeY(index) - dp(15), paint);
        }

        drawNode(canvas, centerX, gatewayY, "Gateway", gatewayAddress);

        for (int index = 0; index < endpointAddresses.size(); index++) {
            String label = index == 0 ? "This phone" : "Endpoint";
            drawNode(canvas, nodeX(index), nodeY(index), label, endpointAddresses.get(index));
        }
    }


    private float nodeX(int index) {
        return getWidth() * (index % 2 == 0 ? 0.25f : 0.75f);
    }


    private float nodeY(int index) {
        return dp(105 + (index / 2) * 70);
    }


    private void drawNode(Canvas canvas, float x, float y, String title, String address) {
        float halfWidth = Math.min(dp(69), getWidth() * 0.22f);
        paint.setColor(AppViews.BACKGROUND);
        canvas.drawRoundRect(
            x - halfWidth, y - dp(20), x + halfWidth, y + dp(23), dp(8), dp(8), paint
        );
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setColor(AppViews.ACCENT);
        paint.setTextSize(sp(12));
        canvas.drawText(title, x, y - dp(3), paint);
        paint.setColor(AppViews.TEXT);
        paint.setTextSize(sp(11));

        float availableWidth = Math.max(1, halfWidth * 2 - dp(8));
        float textWidth = paint.measureText(address);

        if (textWidth > availableWidth) {
            paint.setTextSize(paint.getTextSize() * availableWidth / textWidth);
        }

        canvas.drawText(address, x, y + dp(13), paint);
    }


    private int dp(float value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }


    @SuppressWarnings("deprecation")
    private float sp(float value) {
        return value * getResources().getDisplayMetrics().scaledDensity;
    }
}
