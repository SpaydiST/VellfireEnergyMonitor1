package com.vellfire.energymonitor;

public class HybridState {

    public enum Mode {
        STOPPED("ГОТОВ / СТОЯНКА"),
        UNKNOWN("НЕТ ДАННЫХ"),
        COAST("ДВИЖЕНИЕ"),
        IDLE("ХОЛОСТОЙ ХОД"),
        EV_DRIVE("ЭЛЕКТРОТЯГА (EV)"),
        ENGINE_DRIVE("ДВИЖЕНИЕ НА ДВС"),
        HYBRID_ASSIST("РАЗГОН: ДВС + ЭЛЕКТРОМОТОР"),
        CHARGING_IDLE("ЗАРЯД ВВБ ОТ ДВС"),
        REGENERATION("РЕКУПЕРАЦИЯ (ТОРМОЖЕНИЕ)");

        private final String title;

        Mode(String title) {
            this.title = title;
        }

        public String getTitle() {
            return title;
        }
    }

    public Mode mode = Mode.UNKNOWN;
    public double soc = Double.NaN, voltage = Double.NaN, current = Double.NaN;
    public double batteryTemp = Double.NaN, ecuVoltage = Double.NaN;
    public double coolant = Double.NaN, load = Double.NaN, throttle = Double.NaN;
    public int rpm = -1, speed = -1;
    public boolean isConnected, isDemoMode;

    void clearBattery() {
        soc = voltage = current = batteryTemp = Double.NaN;
    }

    public double getPowerKw() {
        return (voltage * current) / 1000.0;
    }
}
