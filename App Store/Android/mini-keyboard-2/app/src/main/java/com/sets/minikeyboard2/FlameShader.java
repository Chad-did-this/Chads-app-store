package com.sets.minikeyboard2;

import android.annotation.TargetApi;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.RuntimeShader;
import android.graphics.Shader;

@TargetApi(33)
final class FlameShader {

    private static final String SOURCE = """
            uniform shader artwork;
            uniform float2 textureSize;
            uniform float4 region;
            uniform float seconds;
            uniform float4 swordPose;

            float edgeDistance(float2 p, float2 a, float2 b) {
                float2 v = b - a;
                return (v.x * (p.y - a.y) - v.y * (p.x - a.x)) / length(v);
            }

            float outsideCube(float2 p) {
                float d = edgeDistance(p, float2(.515,.100), float2(.807,.296));
                d = min(d, edgeDistance(p, float2(.807,.296), float2(.805,.653)));
                d = min(d, edgeDistance(p, float2(.805,.653), float2(.478,.887)));
                d = min(d, edgeDistance(p, float2(.478,.887), float2(.179,.695)));
                d = min(d, edgeDistance(p, float2(.179,.695), float2(.178,.340)));
                d = min(d, edgeDistance(p, float2(.178,.340), float2(.515,.100)));
                return smoothstep(.003,.042,-d);
            }

            float oval(float2 p, float2 center, float2 radius) {
                float2 n = (p-center)/radius;
                return exp(-dot(n,n)*1.45);
            }

            half4 main(float2 position) {
                float2 p = (position - region.xy) / region.zw;
                float t = seconds;
                float outer = outsideCube(p);

                float leftFlame = oval(p,float2(.275,.270),float2(.20,.23));
                float lowerFlame = oval(p,float2(.49,.855),float2(.28,.14));
                float rightSmoke = oval(p,float2(.865,.52),float2(.15,.22));
                float leftSmoke = oval(p,float2(.135,.60),float2(.14,.25));
                float flameRegion = clamp(leftFlame+lowerFlame+rightSmoke+leftSmoke,0.0,1.0);

                float waves = sin(p.y*47.0+p.x*19.0+t*2.7)
                            + .44*sin(p.y*103.0-p.x*38.0+t*4.1);
                float rise = sin(p.y*58.0+p.x*12.0+t*3.4);
                float2 shift = float2(.0105*waves,.0085*rise) * outer * (.28+.86*flameRegion);

                float sword = smoothstep(.30,.37,p.x) * (1.0-smoothstep(.65,.72,p.x))
                            * smoothstep(.10,.18,p.y) * (1.0-smoothstep(.77,.84,p.y));
                float2 pivot = float2(.505,.475);
                float2 q = p - pivot - swordPose.zw;
                float2 sourceSword = pivot + float2(q.x*swordPose.x+q.y*swordPose.y,
                                                     -q.x*swordPose.y+q.y*swordPose.x);
                float2 base = mix(p, sourceSword, sword);
                float4 fixedColor = artwork.eval(clamp(base,0.0,1.0)*textureSize);
                float4 movingColor = artwork.eval(clamp(base+shift,0.0,1.0)*textureSize);
                float4 color = mix(fixedColor,movingColor,outer*.98);

                float3 rgb = color.rgb / max(color.a,.001);
                float redHeat = smoothstep(.035,.44,rgb.r-max(rgb.g*.82,rgb.b*.86));
                float fire = redHeat*smoothstep(.14,.72,rgb.r);
                float travelingGlow = sin(p.y*55.0+p.x*17.0+t*4.7)*.5+.5;
                float flicker = .5*sin(t*5.8+p.x*29.0-p.y*9.0)
                              + .3*sin(t*9.9+p.y*35.0)
                              + .2*sin(t*15.2+p.x*53.0);
                float pulse = .10+.14*flicker+.14*travelingGlow;

                rgb += rgb*fire*pulse;
                rgb.r += fire*(.025+.022*travelingGlow);
                rgb.g += fire*(.01+.022*travelingGlow);

                float purple = smoothstep(.015,.21,rgb.b-rgb.g)*outer;
                rgb *= 1.0+purple*.085*sin(p.y*22.0+t*2.8);

                return half4(clamp(rgb,0.0,1.0)*color.a,color.a);
            }
            """;

    private final RuntimeShader shader;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

    FlameShader(Bitmap artwork) {
        BitmapShader texture = new BitmapShader(artwork, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
        texture.setFilterMode(BitmapShader.FILTER_MODE_LINEAR);

        shader = new RuntimeShader(SOURCE);
        shader.setInputShader("artwork", texture);
        shader.setFloatUniform("textureSize", artwork.getWidth(), artwork.getHeight());
        paint.setShader(shader);
    }

    void draw(Canvas canvas, RectF region, float seconds, SwordMotion.Pose pose) {
        shader.setFloatUniform("region", region.left, region.top, region.width(), region.height());
        shader.setFloatUniform("seconds", seconds);
        shader.setFloatUniform("swordPose", (float) Math.cos(pose.angle),
                (float) Math.sin(pose.angle), pose.dx, pose.dy);
        canvas.drawRect(region, paint);
    }
}
