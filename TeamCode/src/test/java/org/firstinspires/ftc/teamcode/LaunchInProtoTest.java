package org.firstinspires.ftc.teamcode;

import static org.junit.Assert.assertEquals;

import com.pedropathing.drivetrain.Drivetrain;
import com.pedropathing.follower.Follower;
import com.qualcomm.robotcore.hardware.DcMotor;
import com.qualcomm.robotcore.hardware.DcMotorEx;
import com.qualcomm.robotcore.hardware.HardwareMap;
import com.qualcomm.robotcore.hardware.PIDFCoefficients;
import com.qualcomm.robotcore.hardware.VoltageSensor;

import org.firstinspires.ftc.teamcode.base.OpModeHarness;
import org.firstinspires.ftc.teamcode.base.odometry.PinpointSource;
import org.firstinspires.ftc.teamcode.base.RobotFactory;
import org.firstinspires.ftc.teamcode.base.Tracker;
import org.firstinspires.ftc.teamcode.pedro.Constants;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.lang.reflect.Proxy;
import java.util.function.BiFunction;
import java.util.function.Function;

/** LaunchInProto: the launcher motor and the intake motor alone, the bumper and the triggers independent. */
public class LaunchInProtoTest {

    /** A motor that records what was written, and reports a velocity a test sets. */
    static final class FakeMotor {
        double speedFraction;
        double targetVelocity;
        double velocity;
        double volts;
        DcMotor.ZeroPowerBehavior zeroPowerBehavior;
        PIDFCoefficients gains;

        <T> T as(Class<T> type) {
            return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type},
                    (proxy, method, args) -> {
                        switch (method.getName()) {
                            case "setPower": speedFraction = (Double) args[0]; return null;
                            case "setVelocity": targetVelocity = (Double) args[0]; return null;
                            case "getVelocity": return velocity;
                            case "getVoltage": return volts;
                            case "setZeroPowerBehavior":
                                zeroPowerBehavior = (DcMotor.ZeroPowerBehavior) args[0];
                                return null;
                            case "setPIDFCoefficients":
                                gains = (PIDFCoefficients) args[1];
                                return null;
                            default:
                                Class<?> r = method.getReturnType();
                                if (r == boolean.class) return false;
                                if (r == double.class) return 0.0;
                                if (r == int.class) return 0;
                                return null;
                        }
                    }));
        }
    }

    private final FakeMotor launcherMotor = new FakeMotor();
    private final FakeMotor intakeMotor = new FakeMotor();
    private final FakeMotor battery = new FakeMotor();
    private int launcherLookups;
    private int intakeLookups;
    private LaunchInProto proto;
    private OpModeHarness h;

    @Before
    public void setUp() {
        LaunchInProto.launchers = map -> {
            launcherLookups++;
            return new Launcher(launcherMotor.as(DcMotorEx.class), battery.as(VoltageSensor.class));
        };
        LaunchInProto.intakeMotors = map -> {
            intakeLookups++;
            return intakeMotor.as(DcMotor.class);
        };
        battery.volts = 12;
        proto = new LaunchInProto();
        h = new OpModeHarness(proto);
    }

    @After
    public void tearDown() {
        LaunchInProto.launchers = LaunchInProto::launcherMotorAlone;
        LaunchInProto.intakeMotors = LaunchInProto::intakeMotorAlone;
    }

    @Test
    public void onlyTheLauncherMotorAndTheIntakeMotorAreLookedUp() {
        BiFunction<HardwareMap, Drivetrain, Follower> followers = RobotFactory.follower;
        Function<HardwareMap, PinpointSource> pinpoints = RobotFactory.pinpoint;
        RobotFactory.follower = (map, drivetrain) -> {
            throw new AssertionError("no follower is made");
        };
        RobotFactory.pinpoint = map -> {
            throw new AssertionError("no Pinpoint is looked up");
        };
        try {
            h.init();
            h.start();
            h.loops(3, 0);
            h.stop();
        } finally {
            RobotFactory.follower = followers;
            RobotFactory.pinpoint = pinpoints;
        }
        assertEquals("no drive motor or IMU", 0, h.lookups);
        assertEquals(1, launcherLookups);
        assertEquals(1, intakeLookups);
    }

    @Test
    public void theMotorsAreSetUpAsTheRobotsOwn() {
        h.init();
        assertEquals("the robot's P", Constants.launcher_P_ctrlUnitsPerTickPerS,
                launcherMotor.gains.p, 0);
        assertEquals("the intake brakes, as Intake's does",
                DcMotor.ZeroPowerBehavior.BRAKE, intakeMotor.zeroPowerBehavior);
        h.stop();
    }

    @Test
    public void theLaunchersFIsScaledByTheBatterysReadingAtSpinUp() {
        h.init();
        h.start();
        battery.volts = 13;
        h.gamepad1.right_bumper = true;
        h.loop();
        assertEquals("F for 1000 ticks/s at 13 V",
                Launcher.motFCtrlUnitsPerTickPerSecondAt(1000, 13), launcherMotor.gains.f, 1e-9);
        assertEquals("less than at 12 V", 12.0 / 13.0,
                launcherMotor.gains.f / Launcher.motFCtrlUnitsPerTickPerSecondAt(1000, 12), 1e-9);
        h.stop();
    }

    @Test
    public void theBumperAndTheTriggersDoNotDependOnEachOther() {
        h.init();
        h.start();

        h.gamepad1.right_bumper = true;
        h.loop();
        assertEquals("the bumper alone spins the launcher", 1000, launcherMotor.targetVelocity, 0);
        assertEquals("and leaves the intake still", 0, intakeMotor.speedFraction, 0);

        h.gamepad1.right_bumper = false;
        h.gamepad1.right_trigger = 0.6f;
        h.loop();
        assertEquals("let go, the launcher stops", 0, launcherMotor.targetVelocity, 0);
        assertEquals("the trigger alone runs the intake", 0.6, intakeMotor.speedFraction, 1e-6);

        h.gamepad1.right_bumper = true;
        h.gamepad1.left_trigger = 0.2f;
        h.loop();
        assertEquals("both at once", 1000, launcherMotor.targetVelocity, 0);
        assertEquals("the right trigger less the left", 0.4, intakeMotor.speedFraction, 1e-6);
        assertEquals(0.4, (Double) Tracker.values().get("intake/speed"), 1e-6);

        h.stop();
        assertEquals("stopped at STOP", 0, launcherMotor.targetVelocity, 0);
        assertEquals(0, intakeMotor.speedFraction, 0);
    }

    @Test
    public void theTargetStartsAt1000AndStepsBy50And5From50To2500() {
        h.init();
        h.start();
        assertEquals(1000, proto.targetTicksPerSecond, 0);

        h.gamepad1.dpad_up = true;
        h.loop();
        h.loop();
        h.gamepad1.dpad_up = false;
        h.loop();
        assertEquals("one press, held for two loops, one step", 1050, proto.targetTicksPerSecond, 0);

        h.gamepad1.dpad_right = true;
        h.loop();
        h.gamepad1.dpad_right = false;
        h.loop();
        assertEquals(1055, proto.targetTicksPerSecond, 0);
        for (int i = 0; i < 2; i++) {
            h.gamepad1.dpad_left = true;
            h.loop();
            h.gamepad1.dpad_left = false;
            h.loop();
        }
        assertEquals(1045, proto.targetTicksPerSecond, 0);

        for (int i = 0; i < 40; i++) {
            h.gamepad1.dpad_up = true;
            h.loop();
            h.gamepad1.dpad_up = false;
            h.loop();
        }
        assertEquals("no faster than 2500", 2500, proto.targetTicksPerSecond, 0);

        for (int i = 0; i < 60; i++) {
            h.gamepad1.dpad_down = true;
            h.loop();
            h.gamepad1.dpad_down = false;
            h.loop();
        }
        assertEquals("no slower than 50", 50, proto.targetTicksPerSecond, 0);
        assertEquals(50.0, (Double) Tracker.values().get("launcher/proto_target_tps"), 0);
        h.stop();
    }
}
