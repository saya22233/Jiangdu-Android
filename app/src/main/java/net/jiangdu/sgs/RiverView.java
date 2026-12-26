package net.jiangdu.sgs;

import android.graphics.*;
import android.view.View;
import android.content.Context;
import java.util.Random;

/** Scalable, locally drawn masthead; all coordinates use a 400 by 290 design grid. */
final class RiverView extends View {
    private final Paint ink = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Random rng = new Random();
    private Canvas c;
    RiverView(Context context) { super(context); setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO); }
    @Override protected void onMeasure(int w,int h) {
        int width = MeasureSpec.getSize(w);
        setMeasuredDimension(width, Math.round(width*0.725f));
    }
    private void line(float x, float y, float dx, float dy, float width, int color) {
        ink.setColor(color); ink.setStrokeWidth(width); c.drawLine(x,y,x+dx,y+dy,ink);
    }
    private void shape(int color, float... pts) {
        Path p = new Path();
        p.moveTo(pts[0],pts[1]);
        for(int i=2;i<pts.length;i+=2)p.lineTo(pts[i],pts[i+1]);
        p.close(); ink.setColor(color); c.drawPath(p,ink);
    }
    private void hill(int color,int base,float rough,int... profile) {
        Path p = new Path(); p.moveTo(profile[0],base);
        float jitter = 0;
        for(int i=0;i<profile.length-2;i+=2) {
            for(int x=profile[i];x<profile[i+2];x++) {
                float t = (x-profile[i])/(float)(profile[i+2]-profile[i]);
                jitter=jitter*.87f+(rng.nextFloat()-.5f)*rough;
                float y = profile[i+1]*(1-t)+profile[i+3]*t+jitter;
                p.lineTo(x,y);
            }
        }
        p.lineTo(profile[profile.length-2],base); p.close();
        ink.setShader(new LinearGradient(0,base-74,0,base,color, (color & 0xffffff)|0x18000000, Shader.TileMode.CLAMP));
        c.drawPath(p,ink); ink.setShader(null);
    }
    private void pine(float x,float y,float size) {
        int shade=0xff1b504d;
        line(x,y,-size*.09f,-size,1,shade);
        for(int i=1;i<=7;i++){
            float v=i/9f, h=y-size*(1-v), b=size*v*.34f, a=x-size*(1-v)*.09f;
            shape(shade,a-b,h+1,a,h-size*.25f,a+b*.8f,h+2,a,h);
        }
    }
    @Override protected void onDraw(Canvas surface) {
        rng.setSeed(81); c=surface;
        float k=getWidth()/400f;
        c.save(); c.scale(k,k);
        ink.setColor(0xffd65433); c.drawCircle(253,79,39,ink);
        for(int i=0;i<23;i++)line(190+rng.nextInt(95),94+rng.nextInt(20),rng.nextInt(70),0,1,0x66f8f6ee);
        hill(0xffb3cdc1,168,2,0,97,35,114,74,79,90,89,103,84,131,110,147,101,159,103,186,123,205,115,212,119,255,98,289,116,307,91,322,98,356,61,401,110);
        hill(0xff62918b,188,2.6f,0,80,30,92,55,60,64,65,74,60,84,80,97,87,125,130,141,121,161,140,172,138,212,168,235,171,298,136,345,142,401,98);
        hill(0xff38716c,181,2,210,180,262,147,277,151,293,125,304,131,330,98,340,104,354,96,365,106,400,62);
        hill(0xff195755,203,1.8f,0,89,20,108,32,100,50,121,68,126,80,149,98,154,116,170,129,166,160,191,185,202);
        hill(0xff245e59,204,1.7f,252,201,295,185,319,161,347,158,361,147,378,150,400,127);
        for(int i=0;i<50;i++){
            float x=rng.nextInt(118), y=142+x*.53f+rng.nextInt(9);
            pine(x,y,6+rng.nextFloat()*19);
        }
        shape(0xff194e4a,0,141,46,164,82,181,130,199,154,204,0,207);
        for(int i=0;i<23;i++) {
            float x=312+rng.nextInt(90);
            pine(x,199-(x-312)*.24f,7+rng.nextFloat()*12);
        }
        shape(0xff265b56,294,201,371,180,400,174,400,200);
        ink.setShader(new LinearGradient(0,201,0,281,0xffcfdfd4,0x00f8f6ee, Shader.TileMode.CLAMP));
        c.drawRect(0,201,400,282,ink); ink.setShader(null);
        for(int i=0;i<205;i++) {
            int y=201+rng.nextInt(67);
            line(rng.nextInt(424)-24,y,3+rng.nextInt(51),0,.28f+rng.nextFloat()*.65f,
                i%4==0 ? 0x5293b9ac : 0xbafffbee);
        }
        for(int i=0;i<28;i++)line(218+rng.nextInt(53),203+rng.nextInt(46),2+rng.nextInt(19),0,.8f,0x56e58654);
        for(int i=0;i<5;i++){
            float x=new int[]{134,149,160,194,182}[i],y=new int[]{68,55,73,49,43}[i];
            shape(0xff224945,x-6,y-2,x,y,x+5,y-4,x,y+2);
        }
        // Two fan-shaped sails, mast, pennant, wake and hull.
        int dark=0xff133c40;
        line(205,146,0,84,1.5f,dark); line(179,174,0,56,1,dark);
        shape(0xffc5452c,205,146,198,146,187,142,191,147,185,149,197,151,205,151);
        shape(0xffb54127,202,154,182,174,187,196,183,218,202,221);
        shape(0xffda5934,208,158,228,178,236,213,208,220);
        shape(dark,176,179,163,200,158,215,176,218);
        for(int i=0;i<5;i++) {
            line(208,177+i*9,20+2*i,2-i*1.6f,.7f,0x662e3023);
            line(201,174+i*10,-16,2-i*.7f,.7f,0x66342b22);
        }
        line(205,153,42,72,.7f,dark); line(178,176,-30,47,.6f,dark);
        shape(dark,140,220,165,225,230,225,252,217,240,231,160,233,150,229);
        for(int i=0;i<25;i++)line(155+rng.nextInt(73),234+rng.nextInt(15),3+rng.nextInt(26),0,.8f,i%2==0?0x5535615a:0x66ce6c48);
        c.restore(); c=null;
    }
}
