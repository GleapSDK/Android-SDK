package io.gleap;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.os.BatteryManager;
import android.os.PowerManager;

import org.junit.After;
import org.junit.Test;

/**
 * Unit tests for Wave 1 and Wave 3 PhoneMeta / device-type telemetry helpers.
 */
public class PhoneMetaTelemetryTest {

    @After
    public void resetStartTime() {
        PhoneMeta.setStartTimeForTesting(0);
    }

    @Test
    public void computeBatteryLevelGuardsInvalidLevelAndZeroScale() {
        assertEquals(-1f, PhoneMeta.computeBatteryLevel(-1, 100), 0.001f);
        assertEquals(-1f, PhoneMeta.computeBatteryLevel(50, 0), 0.001f);
        assertEquals(-1f, PhoneMeta.computeBatteryLevel(50, -1), 0.001f);
        assertEquals(75f, PhoneMeta.computeBatteryLevel(75, 100), 0.001f);
        assertEquals(50f, PhoneMeta.computeBatteryLevel(1, 2), 0.001f);
    }

    @Test
    public void formatBatteryStateIncludesWirelessCharging() {
        assertEquals("Charging (USB)", PhoneMeta.formatBatteryState(
                BatteryManager.BATTERY_STATUS_CHARGING, BatteryManager.BATTERY_PLUGGED_USB));
        assertEquals("Charging (AC)", PhoneMeta.formatBatteryState(
                BatteryManager.BATTERY_STATUS_CHARGING, BatteryManager.BATTERY_PLUGGED_AC));
        assertEquals("Charging (Wireless)", PhoneMeta.formatBatteryState(
                BatteryManager.BATTERY_STATUS_CHARGING, BatteryManager.BATTERY_PLUGGED_WIRELESS));
        assertEquals("Charging", PhoneMeta.formatBatteryState(
                BatteryManager.BATTERY_STATUS_CHARGING, 0));
        assertEquals("Full", PhoneMeta.formatBatteryState(
                BatteryManager.BATTERY_STATUS_FULL, 0));
        assertEquals("Unplugged", PhoneMeta.formatBatteryState(
                BatteryManager.BATTERY_STATUS_DISCHARGING, 0));
    }

    @Test
    public void thermalStatusNameMapsKnownAndUnknownStates() {
        assertEquals("NONE", PhoneMeta.thermalStatusName(PowerManager.THERMAL_STATUS_NONE));
        assertEquals("LIGHT", PhoneMeta.thermalStatusName(PowerManager.THERMAL_STATUS_LIGHT));
        assertEquals("MODERATE", PhoneMeta.thermalStatusName(PowerManager.THERMAL_STATUS_MODERATE));
        assertEquals("SEVERE", PhoneMeta.thermalStatusName(PowerManager.THERMAL_STATUS_SEVERE));
        assertEquals("CRITICAL", PhoneMeta.thermalStatusName(PowerManager.THERMAL_STATUS_CRITICAL));
        assertEquals("EMERGENCY", PhoneMeta.thermalStatusName(PowerManager.THERMAL_STATUS_EMERGENCY));
        assertEquals("SHUTDOWN", PhoneMeta.thermalStatusName(PowerManager.THERMAL_STATUS_SHUTDOWN));
        assertEquals("UNKNOWN", PhoneMeta.thermalStatusName(999));
    }

    @Test
    public void calculateDurationInDoubleGuardsUninitializedStartTime() {
        PhoneMeta.setStartTimeForTesting(0);
        assertEquals(0.0, PhoneMeta.calculateDurationInDouble(), 0.0001);

        PhoneMeta.setStartTimeForTesting(System.currentTimeMillis() - 2500);
        assertTrue(PhoneMeta.calculateDurationInDouble() >= 2.0);
    }

    @Test
    public void tabletDetectionUsesSixHundredDpThreshold() {
        assertFalse(GleapHelper.isTabletSmallestWidthDp(0));
        assertFalse(GleapHelper.isTabletSmallestWidthDp(360));
        assertFalse(GleapHelper.isTabletSmallestWidthDp(599));
        assertTrue(GleapHelper.isTabletSmallestWidthDp(600));
        assertTrue(GleapHelper.isTabletSmallestWidthDp(800));
    }
}
