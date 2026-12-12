package com.vellfire.energymonitor;

import android.content.Context;
import android.graphics.*;
import android.util.AttributeSet;
import android.view.View;

import java.util.Locale;

/** Landscape energy display. All dimensions below are in design units. */
public final class EnergyFlowView extends View {
    private static final int ICE = 0xFFFFAD56, EV = 0xFF42DEFF, REGEN = 0xFF55F5AE;
    private static final int WHITE = 0xFFF0F7FC, MUTED = 0xFF97ADC0, NIGHT = 0xFF060C12;
    private static final Typeface MEDIUM = Typeface.create("sans-serif-medium", Typeface.NORMAL);
    private static final Typeface BOLD = Typeface.create("sans-serif", Typeface.BOLD);
    private static final Typeface LOGO = Typeface.create("sans-serif", Typeface.BOLD_ITALIC);
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Path shape = new Path(), arrow = new Path();
    private final Paint image = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final String[] numbers = new String[6];
    private static final String[] LABELS = {"Скорость", "Обороты", "Мощность ВВБ", "Напряжение", "Ток", "Темп. ВВБ"};
    private static final String[] UNITS = {"км/ч", "об/мин", "кВт", "В", "А", "°C"};
    private final float[] level = new float[6];
    private final float[] goal = new float[6];
    private static final int ENGINE = 0, DRIVE = 1, RETURN = 2, CHARGE = 3, ELECTRIC = 4, GAS = 5;
    private final Track engine = new Track(402,149, 305,149, 305,205);
    private final Track motor = new Track(405,283, 305,283, 305,227);
    private final Track cable = new Track(676,216, 591,216, 591,283, 523,283);
    private final Track refill = new Track(591,216, 676,216);
    private final Track generator = new Track(525,149, 591,149, 591,216);
    private final Track upper = new Track(288,204, 288,97);
    private final Track lower = new Track(288,228, 288,335);
    private final Track[] routes = {engine, motor, cable, generator, upper, lower};

    private Bitmap plate;
    private float scale, centerX, centerY, bodyScale;
    private String title = "", percent = "";
    private int accent = MUTED;
    private boolean demo, online, valid;
    private float soc, targetSoc, roadSpeed, targetSpeed, watts, rpm;
    private float phase, tread, rotor;
    private long previousTime;

    public EnergyFlowView(Context context) { this(context, null); }
    public EnergyFlowView(Context context, AttributeSet attrs) {
        super(context, attrs);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeJoin(Paint.Join.ROUND);
        p.setTextAlign(Paint.Align.CENTER);
        arrow.moveTo(-6,-6);
        arrow.lineTo(3,0);
        arrow.lineTo(-6,6);
    }

    private static String decimal(double v) {
        return String.format(Locale.getDefault(), "%.1f", v);
    }

    public void updateState(HybridState s) {
        demo = s.isDemoMode;
        online = !demo && s.isConnected;
        targetSpeed = Math.max(0, s.speed);
        rpm = Math.max(0, s.rpm);
        watts = (float) Math.abs(s.getPowerKw());
        targetSoc = Math.max(0, Math.min(100, (float) s.soc));
        if (!valid) soc = targetSoc;
        valid = true;
        percent = decimal(targetSoc) + "%";
        numbers[0] = Integer.toString(s.speed);
        numbers[1] = Integer.toString(s.rpm);
        numbers[2] = decimal(s.getPowerKw());
        numbers[3] = decimal(s.voltage);
        numbers[4] = decimal(s.current);
        numbers[5] = decimal(s.batteryTemp);
        java.util.Arrays.fill(goal, 0);
        switch (s.mode) {
            case HYBRID_ASSIST:
                title = "Гибридный разгон";
                accent = ICE;
                goal[ENGINE] = goal[DRIVE] = goal[ELECTRIC] = goal[GAS] = 1;
                break;
            case EV_DRIVE:
                title = "Электротяга";
                accent = EV;
                goal[DRIVE] = goal[ELECTRIC] = 1;
                break;
            case REGENERATION:
                title = "Рекуперация";
                accent = REGEN;
                goal[RETURN] = goal[ELECTRIC] = 1;
                break;
            case CHARGING_IDLE:
                title = "Заряд от ДВС";
                accent = REGEN;
                goal[CHARGE] = goal[GAS] = 1;
                break;
            case ENGINE_DRIVE:
                title = "Тяга ДВС";
                accent = ICE;
                goal[ENGINE] = goal[GAS] = 1;
                break;
            default:
                title = "Стоянка";
                accent = MUTED;
        }
        setContentDescription((demo ? "Демо. " : "") + title + ". Заряд " + percent
                + ". Скорость " + numbers[0] + " км/ч. " + numbers[1] + " об/мин. "
                + numbers[2] + " кВт. " + numbers[3] + " В. " + numbers[4] + " А. " + numbers[5] + " °C");
        invalidate();
    }

    public void waiting(boolean connected) {
        valid = demo = false;
        online = connected;
        title = connected ? "Ожидание данных" : "Нет данных";
        setContentDescription(title);
        accent = MUTED;
        percent = "—";
        java.util.Arrays.fill(numbers, "—");
        java.util.Arrays.fill(goal, 0);
        java.util.Arrays.fill(level, 0);
        targetSpeed = roadSpeed = targetSoc = soc = 0;
        invalidate();
    }

    static float uiScale(int w, int h) { return Math.min(w / 1200f, h / 622f); }

    @Override protected void onSizeChanged(int w, int h, int oldW, int oldH) {
        super.onSizeChanged(w, h, oldW, oldH);
        if (w <= 0 || h <= 0) return;
        scale = uiScale(w,h);
        centerX = w * .5f;
        centerY = h * .5f - 14 * scale;
        bodyScale = Math.min(w / 1140f, (h - 216 * scale) / 432f);
        // Keep the static texture within a modest memory budget, including on tablets.
        float ratio = Math.min(1, 1600f / w);
        plate = Bitmap.createBitmap(Math.round(w * ratio), Math.round(h * ratio), Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(plate);
        c.scale(plate.getWidth() / (float) w, plate.getHeight() / (float) h);
        c.drawColor(NIGHT);
        c.save();
        bodyTransform(c);
        chassis(c);
        c.restore();
        c.save();
        c.translate(centerX - 600 * scale, 0);
        c.scale(scale, scale);
        furniture(c, h / scale);
        c.restore();
        previousTime = 0;
    }

    private void bodyTransform(Canvas c) {
        c.translate(centerX - 600 * bodyScale, centerY - 216 * bodyScale);
        c.scale(bodyScale, bodyScale);
    }

    private final RectF screen = new RectF();

    @Override protected void onDraw(Canvas c) {
        super.onDraw(c);
        if (plate == null) return;
        long now = getDrawingTime();
        float dt = previousTime == 0 ? 1f/60 : Math.min(.064f, Math.max(0, (now - previousTime) * .001f));
        previousTime = now;
        boolean moving = tick(dt);
        screen.set(0, 0, getWidth(), getHeight());
        c.drawBitmap(plate, null, screen, image);
        c.save();
        bodyTransform(c);
        liveChassis(c);
        c.restore();
        c.save();
        c.translate(centerX - 600 * scale, 0);
        c.scale(scale, scale);
        readouts(c, getHeight() / scale);
        c.restore();
        if (moving) postInvalidateOnAnimation();
        else previousTime = 0;
    }

    private static float smooth(float a, float b, float t) {
        return Math.abs(a-b) < .003f ? b : a + (b-a) * t;
    }

    private boolean tick(float dt) {
        float ease = 1 - (float)Math.exp(-dt * 9);
        roadSpeed = smooth(roadSpeed, targetSpeed, ease);
        soc = smooth(soc, targetSoc, ease);
        boolean active = roadSpeed > 0 || soc != targetSoc;
        for (int i=0; i<level.length; i++) {
            level[i] = smooth(level[i], goal[i], ease);
            active |= level[i] > 0 || goal[i] > 0;
        }
        // Sixteen repetitions per wrap. Rate is independent of panel refresh rate.
        phase = (phase + dt * (80 + Math.min(180, watts * 7 + rpm * .018f))) % 768;
        tread = (tread + dt * Math.min(84, roadSpeed * 1.35f)) % 12;
        rotor = (rotor + dt * Math.min(350, rpm * .14f)) % 360;
        return active;
    }

    private void ink(int color, float weight) {
        p.setColor(color);
        p.setStyle(weight > 0 ? Paint.Style.STROKE : Paint.Style.FILL);
        if (weight > 0) p.setStrokeWidth(weight);
    }

    private void line(Canvas c, float x, float y, float u, float v, int color, float width) {
        ink(color,width);
        c.drawLine(x,y,u,v,p);
    }

    private void box(Canvas c,float x,float y,float w,float h,float r,int color,float weight) {
        ink(color,weight);
        c.drawRoundRect(x,y,x+w,y+h,r,r,p);
    }

    private void dot(Canvas c, float x,float y,float r,int color,float weight) {
        ink(color,weight);
        c.drawCircle(x,y,r,p);
    }

    private void text(Canvas c,String s,float x,float y,float size,int color,Typeface font) {
        if (s == null) return;
        ink(color,0);
        p.setTextSize(size);
        p.setTypeface(font);
        c.drawText(s,x,y,p);
    }

    private void path(Canvas c,Path route,int color,float width) {
        ink(color,width);
        c.drawPath(route,p);
    }

    // Only the cached plate allocates shaders or builds decorative paths.
    private void metal(Canvas c,float x,float y,float w,float h,float r,int... colors) {
        p.setShader(new LinearGradient(x,y,x,y+h,colors,null,Shader.TileMode.CLAMP));
        box(c,x,y,w,h,r,WHITE,0);
        p.setShader(null);
    }

    private void glow(Canvas c,float x,float y,float r,int color) {
        p.setShader(new RadialGradient(x,y,r,color,color & 0xFFFFFF,Shader.TileMode.CLAMP));
        dot(c,x,y,r,WHITE,0);
        p.setShader(null);
    }

    private void poly(Canvas c,int color,float width,float... points) {
        shape.reset();
        shape.moveTo(points[0],points[1]);
        for (int i=2;i<points.length;i+=2) shape.lineTo(points[i],points[i+1]);
        if (width==0) shape.close();
        path(c,shape,color,width);
    }

    private static int fade(int color,float intensity) {
        return (color & 0xffffff) | (Math.round(255 * Math.max(0,Math.min(1,intensity))) << 24);
    }

    private void furniture(Canvas c,float h) {
        for (int i=0; i<3; i++) {
            float x = 33 + i*15;
            poly(c, i==0 ? 0xFFB4FFE9 : i==1 ? 0xFF48E7CE : 0xFF239CAD,0,
                    x,62,x+15,28,x+26,28,x+11,62);
        }
        text(c,"VELLFIRE",176,49,32,WHITE,LOGO);
        text(c,"H Y B R I D",156,69,15,0xFF6CDACD,MEDIUM);
        line(c,-600,94,1800,94,0xFF223543,1);
        line(c,-600,h-122,1800,h-122,0xFF2C4150,1.4f);
        for (int i=0; i<6; i++) {
            float x = 109+i*196;
            if (i!=0) line(c,x-98,h-97,x-98,h-26,0xFF273945,1.3f);
            text(c,LABELS[i],x,h-81,19,MUTED,MEDIUM);
        }
    }

    private void readouts(Canvas c,float h) {
        p.setTextSize(32);
        p.setTypeface(BOLD);
        float start = 571 - p.measureText(title)*.5f;
        dot(c,start-23,47,12,fade(accent,.13f),0);
        dot(c,start-23,47,5.5f,accent,0);
        text(c,title,571,58,32,WHITE,BOLD);
        int color = demo ? 0xFF75F0DA : MUTED;
        box(c,867,19,142,56,17,demo ? 0xFF10302F : 0xFF101D27,0);
        box(c,867,19,142,56,17,demo ? 0xFF266259 : 0xFF253743,1.4f);
        text(c,"Демо",924,55,23,color,MEDIUM);
        line(c,977,40,984,47,color,2.7f);
        line(c,984,47,977,54,color,2.7f);
        color = online ? REGEN : WHITE;
        box(c,1023,19,143,56,17,0xFF101D27,0);
        box(c,1023,19,143,56,17,online ? 0xFF266259 : 0xFF2A4151,1.4f);
        line(c,1058,33,1058,61,color,2.4f);
        line(c,1058,33,1067,41,color,2.4f);
        line(c,1067,41,1050,54,color,2.4f);
        line(c,1050,40,1067,53,color,2.4f);
        line(c,1067,53,1058,61,color,2.4f);
        text(c,"OBD",1112,55,23,color,BOLD);
        for (int i=0; i<6; i++) {
            if (numbers[i]==null) continue;
            float x = 109+i*196;
            p.setTypeface(MEDIUM);
            p.setTextSize(18);
            float unit = p.measureText(UNITS[i]);
            p.setTypeface(BOLD);
            p.setTextSize(38);
            float size = 38 * Math.min(1, (165-unit)/Math.max(1,p.measureText(numbers[i])));
            p.setTextSize(size);
            float value = p.measureText(numbers[i]);
            int fg = !valid ? MUTED : i==2 && (goal[RETURN]>0 || goal[CHARGE]>0) ? REGEN : WHITE;
            text(c,numbers[i],x-(unit+8)/2,h-32,size,fg,BOLD);
            text(c,UNITS[i],x+(value+8)/2,h-33,18,MUTED,MEDIUM);
        }
    }

    private void chassis(Canvas c) {
        c.save();
        c.scale(1,.52f);
        glow(c,600,415,744,0xFF163847);
        c.restore();
        for (int x=0;x<=1200;x+=32) for (int y=8;y<432;y+=32) {
            dot(c,x,y,1,0x324C8296,0);
        }
        // Mirror the two halves of the cutaway around the vehicle centreline.
        for (int i=0;i<2;i++) {
            c.save();
            if (i==1) { c.translate(0,432); c.scale(1,-1); }
            bodyHalf(c);
            c.restore();
        }
        for (Track t : routes) {
            path(c,t.path,0xFF04101A,20);
            path(c,t.path,0xFF365362,13);
            path(c,t.path,0xFF142E3B,9);
        }
        dot(c,288,216,24,0xFF081822,0);
        dot(c,288,216,19,0xFF547180,2);
        dot(c,288,216,14,0xFF263F4B,0);
        dot(c,288,216,7,0xFFABC8D2,0);
        engineCase(c);
        motorCase(c);
        batteryCase(c);
    }

    private void bodyHalf(Canvas c) {
        shape.reset();
        shape.moveTo(81,216);
        shape.cubicTo(80,144,90,90,138,69);
        shape.cubicTo(181,48,302,44,392,44);
        shape.cubicTo(650,42,941,44,1059,55);
        shape.cubicTo(1104,59,1117,74,1119,109);
        shape.lineTo(1122,216);
        p.setShader(new LinearGradient(0,44,0,216,new int[]{0xFF325A6C,0xFF193847,0xFF112936,0xFF0D202B},null,Shader.TileMode.CLAMP));
        path(c,shape,WHITE,0);
        p.setShader(null);
        path(c,shape,0xFF608A9B,2);
        shape.reset();
        shape.moveTo(92,216);
        shape.cubicTo(94,117,107,91,177,73);
        shape.cubicTo(320,48,918,53,1060,65);
        shape.cubicTo(1108,70,1105,85,1109,216);
        path(c,shape,0xAA80B2C4,1.3f);
        // Windscreen, belt line, rear quarter glass and two sliding door handles.
        shape.reset();
        shape.moveTo(327,216);
        shape.quadTo(330,102,374,69);
        shape.lineTo(498,90);
        shape.quadTo(466,136,468,216);
        path(c,shape,0x55122A35,0);
        path(c,shape,0x534D879E,1.6f);
        poly(c,0xFF0B1C28,0,484,61,795,61,842,83,552,83);
        poly(c,0xFF254654,0,513,65,608,65,625,78,552,78);
        poly(c,0xFF203E4D,0,626,65,789,65,815,78,644,78);
        line(c,561,90,832,90,0x88396473,1.4f);
        line(c,610,44,612,61,0xFF081721,2);
        line(c,790,45,794,60,0xFF081721,2);
        line(c,558,52,593,52,0xFF88A5B0,3);
        line(c,637,52,671,52,0xFF88A5B0,3);
        poly(c,0xFF182F3D,0,408,47,422,13,436,9,443,14,442,41,427,49);
        poly(c,0xFF62909F,1.6f,409,44,422,13,436,9,442,15,438,37);
        line(c,420,24,424,15,0xFFA8DEEE,2.4f);
        shape.reset();
        shape.moveTo(1040,216);
        shape.quadTo(1040,110,1011,79);
        shape.lineTo(1068,89);
        shape.quadTo(1083,125,1085,216);
        path(c,shape,0xFF0A1B27,0);
        path(c,shape,0xFF37586A,1.5f);
        // Lamp clusters and grille.
        glow(c,122,110,74,0x6736BFFF);
        poly(c,0xFF0C212C,0,95,148,104,108,131,82,191,67,170,104,139,112);
        poly(c,0xFF6AC4E5,3,102,135,118,99,143,84,180,73);
        poly(c,0xFFF2FEFF,4,109,124,122,102,144,90,166,83);
        line(c,121,125,152,102,0xFFA7ECFF,2);
        for (int j=0;j<5;j++) line(c,88+j*5,216,91+j*5,154+j*2,0x995B8696,2);
        line(c,127,216,130,148,0xFF41616E,1.5f);
        line(c,130,148,192,103,0xFF41616E,1.5f);
        glow(c,1100,100,60,0x55FF5053);
        poly(c,0xFF6E303D,0,1064,61,1103,72,1114,94,1116,152,1097,132,1083,88);
        poly(c,0xFFFF6469,4,1070,67,1099,78,1108,96,1111,136);
        line(c,1097,90,1101,121,0xFFFFABA1,2.2f);
        // Axle hardware. The rear remains neutral without measured E-Four data.
        for (int x=288; x<=942; x+=654) {
            box(c,x-71,20,142,91,25,0xFF06131D,0);
            box(c,x-73,18,146,96,26,0x883D6376,2);
            box(c,x-14,84,28,47,5,0xFF465C67,0);
            box(c,x-9,94,18,40,4,0xFF122834,0);
            for (int k=0;k<4;k++) line(c,x-13,109+k*5,x+13,109+k*5,0xFF778D97,2);
            metal(c,x-61,23,122,78,18,0xFF526472,0xFF273640,0xFF0B1119,0xFF354D5B,0xFF08121B);
            box(c,x-61,23,122,78,18,0xFFA3B3C0,1.4f);
            for(int k=0;k<3;k++) line(c,x-58,44+k*18,x+58,44+k*18,0xFF050C14,3);
        }
        line(c,942,130,942,216,0xFF071520,17);
        line(c,942,130,942,216,0xFF486675,8);
        line(c,942,130,942,216,0xFF172F3A,4);
        box(c,927,194,30,22,4,0xFF35505D,0);
        line(c,920,206,963,206,0xFF637985,3);
    }

    private void bolt(Canvas c,float x,float y) {
        dot(c,x,y,3.8f,0xFF0A171F,0);
        dot(c,x,y,2.4f,0xFFB2C0C9,0);
        line(c,x-1,y,x+1,y,0xFF51616D,1);
    }

    private void engineCase(Canvas c) {
        box(c,402,110,125,88,17,0x99000408,0);
        metal(c,403,113,121,74,12,0xFFB3C6D0,0xFF425862,0xFF213442);
        for (int j=0;j<4;j++) {
            float x=422+22*j;
            metal(c,x,102,14,31,5,0xFF51677A,0xFFD8E1E5,0xFF354957);
            metal(c,x,171,14,20,5,0xFF2C4150,0xFF95A4B1,0xFF344858);
        }
        metal(c,411,114,104,65,9,0xFFE5F0F6,0xFF94A9B6,0xFF5D737F,0xFF425765);
        box(c,415,119,96,55,7,0xFF23323D,0);
        for (int i=0;i<4;i++) {
            float x=425+14*i;
            line(c,x,128,x,165,0xFF06131C,9);
            line(c,x,128,x,162,0xFF748B96,6);
            line(c,x-1,128,x-1,160,0xFFCBD9E4,2);
        }
        dot(c,494,147,13,0xFF536976,0);
        dot(c,494,147,10,0xFF0C1922,0);
        bolt(c,411,119); bolt(c,516,119); bolt(c,411,176); bolt(c,516,176);
    }

    private void motorCase(Canvas c) {
        box(c,402,246,125,84,18,0x99000509,0);
        metal(c,405,256,118,54,9,0xFFCBD9E3,0xFF455F70,0xFF172731);
        metal(c,417,246,94,74,13,0xFF8296A0,0xFFEBF3F4,0xFF6A7E8C,0xFF293C4A,0xFF617988);
        for (int x=422;x<=502;x+=8) {
            line(c,x,252,x,314,0xAA1B3846,2);
            line(c,x+2,252,x+2,313,0xAAEAF2F5,1.5f);
        }
        dot(c,464,283,41,0xFF0F212D,0);
        dot(c,464,283,39,0xFF9FB5BF,3);
        for(int i=0;i<16;i++) {
            c.save();
            c.rotate(22.5f*i,464,283);
            line(c,464,251,464,260,0xFFBC684B,7);
            line(c,463,251,463,259,0xFFFFCA91,2.2f);
            c.restore();
        }
        dot(c,464,283,18,0xFF3B515F,0);
        dot(c,464,283,13,0xFF0E202D,0);
    }

    private void batteryCase(Canvas c) {
        box(c,682,155,192,131,17,0x9900060C,0);
        metal(c,676,193,23,46,5,0xFFE3F0F8,0xFF697E8C,0xFF33434C);
        metal(c,687,155,180,122,14,0xFFE1EFF6,0xFF8DA6B3,0xFF4A6371,0xFF263B49,0xFF78919F);
        box(c,692,160,170,112,11,0xFF203745,0);
        box(c,699,172,156,88,7,0xFF07161F,0);
        for (int j=0;j<10;j++) {
            int x = 704+15*j;
            metal(c,x,177,11,78,2,0xFF415766,0xFF203542,0xFF2C4150);
            line(c,x+1,166,x+9,166,0xFF8196A3,2);
            line(c,x+1,266,x+9,266,0xFF607887,2);
        }
        bolt(c,696,165); bolt(c,857,165); bolt(c,696,267); bolt(c,857,267);
    }

    private void liveChassis(Canvas c) {
        for(int x=288;x<=942;x+=654) for(int y=62;y<=370;y+=308) {
            for(int j=0;j<9;j++) {
                float u=x-42+j*12-tread;
                line(c,u,y-31,u-6,y-21,0xBB050C13,3);
                line(c,u-6,y-15,u-2,y-3,0x88111920,3);
                line(c,u-2,y+3,u-6,y+15,0xAA050C13,3);
                line(c,u-6,y+21,u,y+31,0xBB050C13,3);
            }
            line(c,x-50,y-35,x+50,y-35,0xAA8C9DA8,1.3f);
        }
        float ice = level[ENGINE], ev = level[DRIVE], regen = level[RETURN], charge = level[CHARGE];
        beam(c,engine,ICE,ice,false,0);
        beam(c,motor,EV,ev,false,cable.length);
        beam(c,cable,EV,ev,false,0);
        beam(c,generator,ICE,charge,false,0);
        beam(c,refill,REGEN,charge,false,generator.length);
        beam(c,motor,REGEN,regen,true,upper.length);
        beam(c,cable,REGEN,regen,true,upper.length+motor.length);

        float forward = Math.max(ice,ev);
        int axle = mix(ice > ev ? ICE : EV,0xFFD8F4FF,Math.min(ice,ev));
        beam(c,upper,axle,forward,false,motor.length+cable.length);
        beam(c,lower,axle,forward,false,motor.length+cable.length);
        beam(c,upper,REGEN,regen,true,0);
        beam(c,lower,REGEN,regen,true,0);
        float drive = Math.max(forward,regen);
        int hub = mix(axle,REGEN,regen);
        dot(c,288,216,25,fade(hub,drive*.14f),0);
        dot(c,288,216,18,fade(hub,drive),3);
        dot(c,288,216,8,fade(hub,drive),0);
        line(c,257,100,319,100,fade(hub,drive),3);
        line(c,257,332,319,332,fade(hub,drive),3);

        float gas=level[GAS], electric=level[ELECTRIC];
        int coil = mix(EV,REGEN,regen);
        box(c,402,111,123,78,13,fade(ICE,gas*.18f),8);
        box(c,402,111,123,78,13,fade(ICE,gas),2);
        c.save();
        c.rotate(rotor,494,147);
        line(c,488,147,500,147,mix(MUTED,ICE,gas),3);
        c.restore();
        dot(c,464,283,41,fade(coil,electric*.16f),10);
        dot(c,464,283,40,fade(coil,electric),2.6f);
        c.save();
        c.rotate(tread*10,464,283);
        for(int i=0;i<3;i++) {
            line(c,464,282,464,274,mix(MUTED,coil,electric),4);
            c.rotate(120,464,283);
        }
        c.restore();
        int cells = soc < 25 ? ICE : REGEN;
        for(int i=0;i<10;i++) {
            float amount = Math.min(1,soc*.1f-i);
            if (amount<=0) break;
            float x=704+15*i;
            box(c,x,177,amount*11,78,2,fade(cells,.85f),0);
            line(c,x,180,x,252,fade(WHITE,.52f*amount),1.6f);
            box(c,x,222,amount*11,33,1,0x20001632,0);
        }
        float incoming = Math.max(regen,charge);
        float pulse = .5f + .5f * (float)Math.sin(phase*Math.PI/96);
        box(c,687,155,180,122,14,fade(REGEN,incoming*(.55f+.45f*pulse)),3);
        text(c,"ДВС",464,91,22,mix(MUTED,ICE,gas),BOLD);
        text(c,"Электромотор",464,349,21,mix(MUTED,coil,electric),BOLD);
        text(c,percent,777,137,35,valid ? cells : MUTED,BOLD);
        text(c,"Батарея",777,310,22,WHITE,MEDIUM);
    }

    private static int mix(int a,int b,float f) {
        return Color.rgb((int)(Color.red(a)*(1-f)+Color.red(b)*f),
                         (int)(Color.green(a)*(1-f)+Color.green(b)*f),
                         (int)(Color.blue(a)*(1-f)+Color.blue(b)*f));
    }

    // One immutable centreline for both directions. The distance offset carries
    // the same pulse across junctions instead of restarting at each bend.
    private static final class Track {
        final Path path = new Path();
        final PathMeasure measure;
        final float length;
        Track(float x,float y,float endX,float endY) {
            path.moveTo(x,y);
            path.lineTo(endX,endY);
            measure = new PathMeasure(path,false);
            length = measure.getLength();
        }
        Track(float x,float y,float cornerX,float cornerY,float endX,float endY) {
            this(x,y,cornerX,cornerY,cornerX,endY,endX,endY);
        }
        Track(float x,float y,float u,float v,float a,float b,float endX,float endY) {
            path.moveTo(x,y);
            path.lineTo(u-Math.signum(u-x)*18,v);
            path.quadTo(u,v,u,v+Math.signum(b-v)*18);
            if (a!=endX) {
                path.lineTo(a,b-Math.signum(b-v)*18);
                path.quadTo(a,b,a+Math.signum(endX-a)*18,b);
            }
            path.lineTo(endX,endY);
            measure = new PathMeasure(path,false);
            length = measure.getLength();
        }
    }

    private final float[] pos=new float[2], tangent=new float[2];

    private void beam(Canvas c,Track t,int color,float strength,boolean reverse,float offset) {
        if (strength<.01f) return;
        path(c,t.path,fade(color,.08f*strength),28);
        path(c,t.path,fade(color,.19f*strength),16);
        path(c,t.path,fade(color,.6f*strength),7);
        path(c,t.path,fade(color,.9f*strength),2);
        for (float d=(phase-offset+768)%48;d<t.length;d+=48) {
            float a = strength*Math.min(1,Math.min(d,t.length-d)/10);
            t.measure.getPosTan(reverse ? t.length-d : d,pos,tangent);
            c.save();
            c.translate(pos[0],pos[1]);
            c.rotate((float)Math.toDegrees(Math.atan2(tangent[1],tangent[0]))+(reverse?180:0));
            line(c,-24,0,-5,0,fade(color,a*.46f),5);
            line(c,-14,0,0,0,fade(WHITE,a*.74f),2);
            path(c,arrow,fade(color,a),6);
            path(c,arrow,fade(WHITE,a),3.2f);
            c.restore();
        }
    }
}
