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
    private static final String[] OBD_LABELS = {"Скорость", "Обороты", "Нагрузка", "Питание ЭБУ", "Дроссель", "Темп. ОЖ"};
    private static final String[] OBD_UNITS = {"км/ч", "об/мин", "%", "В", "%", "°C"};
    private VehicleProfile car = VehicleProfile.VELLFIRE;
    private boolean topView, standard, knownSoc;
    private Track engine, motor, cable, generator, rearCable, rearMotor, shaft;
    private final Track[] wheels = new Track[4];
    private final float[] wheelX = new float[4];
    private static final float[] wheelY = {88,324,88,324};
    private float engineY, motorY;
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
        if (Double.isNaN(v)) return "—";
        return String.format(Locale.getDefault(), "%.1f", v);
    }

    void configure(VehicleProfile profile, boolean overhead) {
        car = profile;
        topView = overhead;
        rebuild();
    }

    private void rebuild() {
        if (getWidth() > 0 && getHeight() > 0) buildPlate(getWidth(), getHeight());
        invalidate();
    }

    public void updateState(HybridState s) {
        demo = s.isDemoMode;
        online = !demo && s.isConnected;
        targetSpeed = Math.max(0, s.speed);
        rpm = Math.max(0, s.rpm);
        boolean basic = !car.hasBattery() || (!demo && car != VehicleProfile.VELLFIRE)
                || (!demo && Double.isNaN(s.soc) && Double.isNaN(s.voltage) && Double.isNaN(s.current));
        if (basic != standard) {
            standard = basic;
            rebuild();
        }
        watts = Double.isNaN(s.getPowerKw()) ? 0 : (float)Math.abs(s.getPowerKw());
        knownSoc = !Double.isNaN(s.soc);
        targetSoc = knownSoc ? Math.max(0, Math.min(100, (float) s.soc)) : 0;
        if (!valid || !knownSoc) soc = targetSoc;
        valid = true;
        percent = knownSoc ? decimal(targetSoc) + "%" : "—";
        numbers[0] = s.speed < 0 ? "—" : Integer.toString(s.speed);
        numbers[1] = s.rpm < 0 ? "—" : Integer.toString(s.rpm);
        numbers[2] = decimal(standard ? s.load : s.getPowerKw());
        numbers[3] = decimal(standard ? s.ecuVoltage : s.voltage);
        numbers[4] = decimal(standard ? s.throttle : s.current);
        numbers[5] = decimal(standard ? s.coolant : s.batteryTemp);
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
            case IDLE:
                title = "Холостой ход";
                accent = ICE;
                goal[GAS] = 1;
                break;
            case COAST:
                title = "Движение";
                accent = MUTED;
                break;
            case UNKNOWN:
                title = "Нет скорости";
                accent = MUTED;
                break;
            default:
                title = "Стоянка";
                accent = MUTED;
        }
        StringBuilder summary = new StringBuilder(demo ? "Демо. " : "Схема. ");
        summary.append(title).append(". ").append(car.label);
        if (knownSoc) summary.append(". Заряд ").append(percent);
        for (int i=0; i<6; i++) summary.append(". ").append((standard ? OBD_LABELS : LABELS)[i])
                .append(" ").append(numbers[i]).append(" ").append((standard ? OBD_UNITS : UNITS)[i]);
        setContentDescription(summary.toString());
        invalidate();
    }

    public void waiting(boolean connected) {
        valid = demo = knownSoc = false;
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
        if (w > 0 && h > 0) buildPlate(w,h);
    }

    private void buildPlate(int w, int h) {
        scale = uiScale(w,h);
        centerX = w * .5f;
        centerY = h * .5f - 14 * scale;
        bodyScale = Math.min(w / 1190f, (h - 216 * scale) / 432f);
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
        tread = (tread + dt * Math.min(320, roadSpeed * 5.2f)) % 360;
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
        text(c,car.badge,176,49,30,WHITE,LOGO);
        text(c,car == VehicleProfile.VELLFIRE ? "ATH20   /   E-FOUR" : "OBD-II   /   " + car.axle,175,71,16,0xFF6CDACD,MEDIUM);
        poly(c,MUTED,2.4f,269,41,276,48,283,41);
        box(c,770,19,83,56,17,0xFF101D27,0);
        box(c,770,19,83,56,17,0xFF2A4151,1.4f);
        text(c,"Вид",811,55,22,WHITE,MEDIUM);
        line(c,-600,94,1800,94,0xFF223543,1);
        line(c,-600,h-122,1800,h-122,0xFF2C4150,1.4f);
        for (int i=0; i<6; i++) {
            float x = 109+i*196;
            if (i!=0) line(c,x-98,h-97,x-98,h-26,0xFF273945,1.3f);
            text(c,(standard ? OBD_LABELS : LABELS)[i],x,h-81,19,MUTED,MEDIUM);
        }
    }

    private void readouts(Canvas c,float h) {
        p.setTextSize(32);
        p.setTypeface(BOLD);
        float start = 531 - p.measureText(title)*.5f;
        dot(c,start-23,online ? 35 : 47,12,fade(accent,.13f),0);
        dot(c,start-23,online ? 35 : 47,5.5f,accent,0);
        text(c,title,531,online ? 46 : 58,32,WHITE,BOLD);
        if (online) text(c,"Потоки по осям условны",531,73,17,MUTED,MEDIUM);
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
            float unit = p.measureText((standard ? OBD_UNITS : UNITS)[i]);
            p.setTypeface(BOLD);
            p.setTextSize(38);
            float size = 38 * Math.min(1, (165-unit)/Math.max(1,p.measureText(numbers[i])));
            p.setTextSize(size);
            float value = p.measureText(numbers[i]);
            int fg = !valid ? MUTED : i==2 && (goal[RETURN]>0 || goal[CHARGE]>0) ? REGEN : WHITE;
            text(c,numbers[i],x-(unit+8)/2,h-32,size,fg,BOLD);
            text(c,(standard ? OBD_UNITS : UNITS)[i],x+(value+8)/2,h-33,18,MUTED,MEDIUM);
        }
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
        // Axle hardware.
        for (int x=230; x<=970; x+=740) {
            box(c,x-71,20,142,91,25,0xFF06131D,0);
            box(c,x-73,18,146,96,26,0x883D6376,2);
            box(c,x-14,84,28,47,5,0xFF465C67,0);
            box(c,x-9,94,18,40,4,0xFF122834,0);
            for (int k=0;k<4;k++) line(c,x-13,109+k*5,x+13,109+k*5,0xFF778D97,2);
            metal(c,x-61,23,122,78,18,0xFF526472,0xFF273640,0xFF0B1119,0xFF354D5B,0xFF08121B);
            box(c,x-61,23,122,78,18,0xFFA3B3C0,1.4f);
            for(int k=0;k<3;k++) line(c,x-58,44+k*18,x+58,44+k*18,0xFF050C14,3);
        }
    }

    private void topWheel(Canvas c, int i, float activity, int color) {
        float x=wheelX[i], y=i%2==0?62:370;
        for(int j=0;j<9;j++) {
            float u=x-42+j*12-(tread % 12);
            line(c,u,y-31,u-6,y-21,0xBB050C13,3);
            line(c,u-6,y-15,u-2,y-3,0x88111920,3);
            line(c,u-2,y+3,u-6,y+15,0xAA050C13,3);
            line(c,u-6,y+21,u,y+31,0xBB050C13,3);
        }
        line(c,x-50,y-35,x+50,y-35,0xAA8C9DA8,1.3f);
        float inner = i%2==0?101:331;
        line(c,x-40,inner,x+40,inner,fade(color,activity),3);
    }

    private void chassis(Canvas c) {
        engineY = car.hasBattery() ? 146 : 206;
        motorY = car.hasEngine() ? 270 : 206;
        wheelX[0] = topView ? 230 : 282;
        wheelX[1] = topView ? 230 : 178;
        wheelX[2] = topView ? 970 : 1022;
        wheelX[3] = topView ? 970 : 918;
        c.save();
        c.scale(1,.5f);
        glow(c,600,444,810,0xFF1E455D);
        c.restore();
        if (topView) {
            for (int x=0;x<=1200;x+=32) for (int y=8;y<432;y+=32)
                dot(c,x,y,1,0x324C8296,0);
            bodyHalf(c);
            c.save();
            c.translate(0,432);
            c.scale(1,-1);
            bodyHalf(c);
            c.restore();
        } else {
            for(int x=-200; x<=1520; x+=78)
                line(c,723+(x-600)*.72f,4,x-114,427,0x20507890,1);
            for(int i=0;i<10;i++) line(c,-140,17+i*23+i*i*2.35f,1360,17+i*23+i*i*2.35f,0x23577C94,1);
            for(int i=0;i<3;i++) {
                c.save();
                c.translate(0, i==0?25:i==1?14:0);
                shape.reset();
                shape.moveTo(160,318);
                shape.lineTo(99,302);
                shape.quadTo(52,290,82,243);
                shape.lineTo(174,123);
                shape.quadTo(207,81,285,79);
                shape.lineTo(1060,79);
                shape.quadTo(1148,81,1126,129);
                shape.lineTo(1036,278);
                shape.quadTo(1018,314,961,318);
                shape.close();
                if (i==2) p.setShader(new LinearGradient(0,80,0,320,new int[]{
                        0xFF24495C,0xFF143043,0xFF0D2030,0xFF163447},null,Shader.TileMode.CLAMP));
                path(c,shape,i==0?0x7300080D:i==1?0xFF091620:WHITE,0);
                p.setShader(null);
                path(c,shape,i==2?0xFF6D96A7:0xFF1B3C4B,1.8f);
                c.restore();
            }
            poly(c,0xFF416577,1.5f,105,238,193,128,267,95,1085,95);
            poly(c,0xFF355565,2,1092,141,1008,275,968,298,186,298);
            line(c,260,330,805,330,0xFF426776,2);
            line(c,260,323,808,323,0xFF143346,4);
            glow(c,120,199,62,0x556FDFFF);
            // Projected hood, split running lights, side glass and sills.
            poly(c,0xFF071726,0,85,242,116,194,163,168,141,206);
            poly(c,0xFFCAFAFF,4,91,232,119,197,159,174);
            line(c,113,216,139,200,0xFF79DEFF,3);
            poly(c,0xFF102536,0,137,171,176,122,222,101,194,139);
            poly(c,0xFFE9FBFF,4,145,161,181,121,212,108);
            poly(c,0xFF456577,1.8f,97,250,146,238,216,138);
            poly(c,0xFF0A1926,0,328,298,413,314,823,314,863,298);
            poly(c,0xFF39586A,0,369,301,426,310,578,310,567,301);
            poly(c,0xFF314E60,0,586,301,597,310,737,310,742,301);
            poly(c,0xFF304F65,0,751,301,746,310,811,310,834,301);
            line(c,508,323,542,323,0xFF88A5B0,2);
            line(c,617,323,651,323,0xFF88A5B0,2);
            poly(c,0xFF0A1C2A,0,803,95,971,95,925,122,846,122);
            poly(c,0xFF426379,1.5f,803,95,846,122,925,122,971,95);
            poly(c,0xFF163448,0,326,313,327,339,317,346,295,339,305,316);
            poly(c,0xFF769DAA,2,326,313,327,339,317,346,295,339,305,316);
            line(c,302,338,314,342,0xFFE8FCFF,2);
            poly(c,0xFF522E40,0,1095,165,1104,175,1049,255,1030,270,1044,225);
            glow(c,1081,209,74,0x66F63850);
            poly(c,0xFFFF636D,5,1094,180,1057,239,1037,258);
            line(c,1048,230,1077,186,0xFFFF7982,2.2f);
            line(c,1068,216,1089,182,0xFFFFB199,1.5f);
        }
        for(int i=0;i<4;i++) {
            float x=wheelX[i], y=wheelY[i];
            if (topView) {
                float inner = i%2==0 ? 101 : 331;
                wheels[i]=new Track(x,206,x,inner);
                line(c,x,206,x,inner,0xFF061018,18);
                line(c,x,206,x,inner,0xFF486379,12);
                line(c,x,206,x,inner,0xFF162431,7);
                continue;
            }
            c.save();
            c.translate(x,y+(i%2==0?54:69));
            c.scale(1.3f,.21f);
            glow(c,0,0,98,0xFF000408);
            c.restore();
            float hub=i<2?230:970;
            float fraction = i%2==0 ? .57f : .35f;
            wheels[i]=new Track(hub,206,hub+(x-hub)*fraction,206+(y-206)*fraction);
            line(c,hub,206,x,y,0xFF061018,24);
            line(c,hub,206,x,y,0xFF486379,17);
            line(c,hub,206,x,y,0xFF162431,11);
        }

        boolean hybrid = car.kind == VehicleProfile.Kind.HYBRID;
        engine = car.hasEngine() && car.front()
                ? (hybrid ? new Track(358,146,304,146,304,206,230,206) : new Track(323,206,230,206)) : null;
        generator = hybrid ? new Track(467,150,505,150,505,205,529,205) : null;
        motor = car.hasBattery() && car.front()
                ? (hybrid ? new Track(332,270,262,270,262,206,230,206) : new Track(332,206,230,206)) : null;
        cable = motor == null ? null : (hybrid ? new Track(533,235,489,235,489,270,444,270) : new Track(533,206,444,206));
        rearCable = car.hasBattery() && car.rear() ? new Track(670,206,753,206) : null;
        rearMotor = rearCable == null ? null : new Track(864,206,970,206);
        shaft = car.shaft() ? (hybrid ? new Track(472,118,716,118,716,206,753,206)
                : new Track(498,206,970,206)) : null;

        for (Track t : new Track[]{engine, generator, motor, cable, rearCable, rearMotor, shaft}) {
            if (t == null) continue;
            path(c,t.path,0xFF060F17,20);
            path(c,t.path,0xFF3F5D6A,13);
            path(c,t.path,0xFF162E3E,9);
        }
        for(int x=230;x<=970;x+=740) {
            dot(c,x,206,22,0xFF020E18,0);
            dot(c,x,206,18,0xFF637E8F,3);
            dot(c,x,206,10,0xFF344D60,0);
        }
        if (car.hasEngine()) {
            c.save();
            c.translate(411,engineY);
            if (!car.hasBattery()) c.scale(1.42f,1.42f);
            c.translate(-464,-149);
            engineCase(c);
            c.restore();
        }
        if (motor!=null) machine(c,387,motorY);
        if (rearMotor!=null) machine(c,809,206);
        if (car.hasBattery()) pack(c);
        if (topView) return;
        for(int i=0;i<4;i++) {
            c.save();
            wheelTransform(c,i);
            tire(c);
            c.restore();
        }
    }

    private void wheelTransform(Canvas c,int i) {
        c.translate(wheelX[i],wheelY[i]);
        float size=i%2==0?.79f:1.04f;
        c.scale(size,size);
        c.rotate(-7);
        c.scale(.95f,.91f);
    }

    private void tire(Canvas c) {
        // Cross-section of the shoulder, tread grooves and bevelled rim.
        float depth = 19;
        for(int i=0;i<28;i++) {
            float u = (27-i)/27f;
            int edge = i%7==3 ? 0xFF0C131B : 0xFF465564;
            p.setShader(new LinearGradient(0,-95,0,72,new int[]{edge,0xFF1A222C,0xFF10161E,0xFF080B0E},null,Shader.TileMode.CLAMP));
            dot(c,depth*u,-22*u,75,WHITE,0);
            p.setShader(null);
        }
        p.setShader(new RadialGradient(-12,-27,101,0xFF4A5464,0xFF070B11,Shader.TileMode.CLAMP));
        dot(c,0,0,74,WHITE,0);
        p.setShader(null);
        dot(c,0,0,74,0xFF51616D,1);
        dot(c,0,0,69,0xFF161E28,2);
        dot(c,0,0,59,0xFF080F17,3);
        p.setShader(new LinearGradient(0,-55,0,55,new int[]{
                0xFFF3FDFF,0xFF8398AB,0xFF485F74,0xFFCCD5DD,0xFF617182},null,Shader.TileMode.CLAMP));
        dot(c,0,0,53,WHITE,6);
        p.setShader(null);
        dot(c,0,0,50,0xFF050E17,0);
        dot(c,0,0,38,0xFF344252,0);
        dot(c,0,0,35,0xFF84909B,1.5f);
        dot(c,0,0,31,0xFF566879,3);
        dot(c,0,0,26,0xFF1D2D40,8);
        box(c,24,-18,14,34,6,0xFFC16248,0);
        line(c,33,-11,33,10,0xFFFFBA78,2);
    }

    private void rim(Canvas c,int i,float activity,int color) {
        c.save();
        wheelTransform(c,i);
        dot(c,0,0,55,fade(color,.15f*activity),11);
        dot(c,0,0,54,fade(color,activity),2.6f);
        c.rotate(-tread);
        for (int j=0;j<5;j++) {
            line(c,0,-12,-12,-47,0xFF111C26,12);
            line(c,0,-12,12,-47,0xFF111C26,12);
            line(c,-1,-11,-13,-47,0xFF839BAF,7);
            line(c,1,-11,13,-47,0xFFB2C7D9,7);
            line(c,-2,-14,-13,-48,0xFFDCEBF6,2.4f);
            line(c,1,-14,12,-48,0xFFFFFFFF,2.4f);
            c.rotate(72);
        }
        dot(c,0,0,17,0xFF74899A,0);
        dot(c,0,0,15,0xFF273946,0);
        for (int j=0;j<5;j++) {
            dot(c,0,11,2.2f,0xFFE5F5FF,0);
            c.rotate(72);
        }
        dot(c,0,0,6,mix(0xFF9DABB6,color,activity),0);
        c.restore();
    }

    private void machine(Canvas c, float x,float y) {
        c.save();
        c.translate(x-464,y-283);
        motorCase(c);
        c.restore();
    }

    private void pack(Canvas c) {
        box(c,530,155,148,125,14,0x8804070F,0);
        metal(c,530,149,140,123,12,0xFFCED8DD,0xFF8195A2,0xFF324254,0xFF132437,0xFF657D8C);
        poly(c,0xFF8DA8B8,0,533,152,549,135,666,135,670,150);
        for(int i=0;i<7;i++) line(c,553+i*16,139,546+i*16,146,0xFF445D6B,3);
        box(c,535,152,130,110,10,0xFF182A3A,0);
        box(c,540,160,120,94,5,0xFF05111A,0);
        for(int i=0;i<10;i++) {
            metal(c,545+i*11.2f,165,8.5f,84,2,0xFF486172,0xFF203445,0xFF2D4355);
        }
        bolt(c,538,157); bolt(c,662,157); bolt(c,538,259); bolt(c,662,259);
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

    private void liveChassis(Canvas c) {
        float gas=level[GAS], ice=level[ENGINE], ev=level[DRIVE];
        float regen=level[RETURN], charge=level[CHARGE];
        beam(c,engine,ICE,ice,false,0);
        beam(c,shaft,ICE,ice,false,0);
        beam(c,generator,REGEN,charge,false,0);
        electricPath(c,cable,motor,ev,regen);
        electricPath(c,rearCable,rearMotor,ev,regen);
        if (car.shaft() && rearMotor!=null) beam(c,rearMotor,ICE,ice,false,shaft.length);

        for (int i=0;i<4;i++) {
            boolean front = i<2;
            boolean driven = front ? car.front() : car.rear();
            float fuel = front ? (engine == null ? 0 : ice) : (shaft == null ? 0 : ice);
            float forward = driven ? Math.max(fuel,ev) : 0;
            float reverse = driven ? regen : 0;
            float active = Math.max(forward,reverse);
            int color = mix(fuel > ev ? ICE : EV,0xFFE0F4FF,Math.min(fuel,ev));
            beam(c,wheels[i],color,forward,false,0);
            beam(c,wheels[i],REGEN,reverse,true,0);
            color = mix(color,REGEN,reverse);
            if (i%2 == 1) {
                float x=front?230:970;
                dot(c,x,206,20,0xFF0D2330,0);
                dot(c,x,206,18,0xFF456073,3);
                dot(c,x,206,20,fade(color,.18f*active),9);
                dot(c,x,206,18,fade(color,active),3);
                dot(c,x,206,8,fade(color,active),0);
            }
            if (topView) topWheel(c,i,active,color);
            else rim(c,i,active,color);
        }

        if (car.hasEngine()) {
            c.save();
            c.translate(411,engineY);
            if (!car.hasBattery()) c.scale(1.42f,1.42f);
            box(c,-62,-38,123,78,13,fade(ICE,gas*.18f),8);
            box(c,-62,-38,123,78,13,fade(ICE,gas),2);
            c.rotate(rotor,30,-2);
            line(c,24,-2,36,-2,mix(MUTED,ICE,gas),3);
            c.restore();
            text(c,"ДВС",411,engineY-(car.hasBattery()?(topView?54:78):83),22,mix(MUTED,ICE,gas),BOLD);
        }
        if (motor!=null) spin(c,387,motorY,"Передний мотор");
        if (rearMotor!=null) spin(c,809,206,"Задний мотор");
        if (car.hasBattery()) {
            int cells = soc < 25 ? ICE : REGEN;
            for(int i=0;i<10;i++) {
                float amount=Math.min(1,soc*.1f-i);
                if (amount<=0) break;
                float x=545+i*11.2f;
                box(c,x,165,amount*8.5f,84,2,fade(cells,.9f),0);
                line(c,x+1,167,x+1,246,fade(WHITE,.54f*amount),1.4f);
                box(c,x,211,amount*8.5f,38,1,0x20001632,0);
            }
            float pulse=.5f+.5f*(float)Math.sin(phase*Math.PI/96);
            box(c,530,149,140,123,12,fade(REGEN,Math.max(regen,charge)*(.55f+.45f*pulse)),3);
            text(c,percent,600,topView?119:123,topView?31:33,knownSoc ? cells : MUTED,BOLD);
            text(c,"Батарея",600,topView?302:294,21,WHITE,MEDIUM);
        }
    }

    private void electricPath(Canvas c,Track supply,Track output,float drive,float regen) {
        if (supply==null) return;
        beam(c,supply,EV,drive,false,0);
        beam(c,output,EV,drive,false,supply.length);
        beam(c,output,REGEN,regen,true,0);
        beam(c,supply,REGEN,regen,true,output.length);
    }

    private void spin(Canvas c,float x,float y,String label) {
        float activity = level[ELECTRIC];
        int coil = mix(EV,REGEN,level[RETURN]);
        dot(c,x,y,41,fade(coil,activity*.16f),10);
        dot(c,x,y,40,fade(coil,activity),2.6f);
        c.save();
        c.translate(x,y);
        c.rotate(-tread*2);
        for(int i=0;i<3;i++) {
            line(c,0,-1,0,-9,mix(MUTED,coil,activity),4);
            c.rotate(120);
        }
        c.restore();
        text(c,label,x+(y>260?16:0),y+(y>260?(topView?69:96):-65),21,mix(MUTED,coil,activity),BOLD);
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
        if (t == null || strength<.01f) return;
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
            line(c,-15,0,-5,0,fade(color,a*.46f),5);
            line(c,-14,0,0,0,fade(WHITE,a*.74f),2);
            path(c,arrow,fade(color,a),6);
            path(c,arrow,fade(WHITE,a),3.2f);
            c.restore();
        }
    }
}
