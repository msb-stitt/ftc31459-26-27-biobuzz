package org.firstinspires.ftc.teamcode;

import com.qualcomm.robotcore.eventloop.opmode.OpMode;
import com.qualcomm.robotcore.eventloop.opmode.TeleOp;
import com.qualcomm.robotcore.hardware.DcMotor;
import com.qualcomm.robotcore.hardware.DcMotorEx;
import com.qualcomm.robotcore.hardware.HardwareMap;
import com.qualcomm.robotcore.hardware.VoltageSensor;
import com.qualcomm.robotcore.util.Range;

import org.firstinspires.ftc.teamcode.base.Tracker;
import org.firstinspires.ftc.teamcode.pedro.Constants;

import java.util.function.Function;

/**
 * The launcher motor and the intake motor, and nothing else: no drive motors,
 * IMU, Pinpoint or servos are looked for, and Pedro Pathing is not used. The
 * robot is not driven. The launcher reads the battery from the Control Hub's
 * own voltage sensor, which is not looked up by name.
 *
 * <ul>
 *   <li>Holding the right bumper spins the launcher at the target; letting go
 *   stops it. Nothing feeds it.</li>
 *   <li>D-pad up and down step the target by 50 ticks/s, and right and left by
 *   5 ticks/s, from 50 ticks/s to 2500 ticks/s. It starts at 1000 ticks/s.</li>
 *   <li>The right trigger, less the left trigger, runs the intake motor.</li>
 * </ul>
 *
 * <p>The bumper and the triggers do not depend on each other: either, or both,
 * may be used at once.
 *
 * <p>The buttons, the triggers and the target set go to the flight log; the
 * launcher logs its own target, measured speed and current under
 * {@code launcher/}, and the intake its speed as {@code intake/speed}. No pose
 * is logged.
 */
@TeleOp(name = "LaunchInProto", group = "1 Experiments")
// 'public' so the robot can run this OpMode. 'public' allows access from any code.
public class LaunchInProto extends OpMode {

    static final double FIRST_TARGET_TICKS_PER_SECOND = 1000;
    /** D-pad up and down. */
    static final double BIG_STEP_TICKS_PER_SECOND = 50;
    /** D-pad right and left. */
    static final double SMALL_STEP_TICKS_PER_SECOND = 5;
    static final double SMALLEST_TARGET_TICKS_PER_SECOND = 50;
    static final double LARGEST_TARGET_TICKS_PER_SECOND = 2500;

    /** Where the launcher comes from: its motor alone. Tests hand in a fake. */
    static Function<HardwareMap, Launcher> launchers = LaunchInProto::launcherMotorAlone;
    /** Where the intake motor comes from. Tests hand in a fake. */
    static Function<HardwareMap, DcMotor> intakeMotors = LaunchInProto::intakeMotorAlone;

    Launcher launcher;
    DcMotor intakeMotor;
    double targetTicksPerSecond;
    boolean dpadUpWasDown;
    boolean dpadDownWasDown;
    boolean dpadRightWasDown;
    boolean dpadLeftWasDown;

    // 'public' to match the parent class. 'public' allows access from any code.
    @Override
    public void init() {
        Tracker.begin(this);
        // Live in AdvantageScope from INIT, at 192.168.43.1, only when the
        // Live NetworkTables switch OpMode has turned it on. For practice only:
        // FTC rule R704 forbids it at competitions.
        Tracker.serveLive();
        Tracker.publish("Constants/thisRobot", Constants.thisRobot.name());
        launcher = launchers.apply(hardwareMap);
        intakeMotor = intakeMotors.apply(hardwareMap);
        intakeMotor.setZeroPowerBehavior(DcMotor.ZeroPowerBehavior.BRAKE);
        runTheIntakeAt(Intake.STOPPED_SPEED_FRACTION);
        targetTicksPerSecond = FIRST_TARGET_TICKS_PER_SECOND;
        Tracker.endInit();
    }

    /** Again and again between INIT and PLAY: init()'s lines kept on the Driver Station. */
    // 'public' to match the parent class. 'public' allows access from any code.
    @Override
    public void init_loop() {
        Tracker.endInitLoop();
    }

    // 'public' to match the parent class. 'public' allows access from any code.
    @Override
    public void start() {
        Tracker.startLogging();
    }

    /** The D-pad, the bumper and the triggers read, each acted on, and the loop logged. */
    // 'public' to match the parent class. 'public' allows access from any code.
    @Override
    public void loop() {
        boolean dpadUpIsDown = gamepad1.dpad_up;
        stepOnThePress("button/dpadUp", dpadUpIsDown, dpadUpWasDown, BIG_STEP_TICKS_PER_SECOND);
        dpadUpWasDown = dpadUpIsDown;

        boolean dpadDownIsDown = gamepad1.dpad_down;
        stepOnThePress("button/dpadDown", dpadDownIsDown, dpadDownWasDown, -BIG_STEP_TICKS_PER_SECOND);
        dpadDownWasDown = dpadDownIsDown;

        boolean dpadRightIsDown = gamepad1.dpad_right;
        stepOnThePress("button/dpadRight", dpadRightIsDown, dpadRightWasDown, SMALL_STEP_TICKS_PER_SECOND);
        dpadRightWasDown = dpadRightIsDown;

        boolean dpadLeftIsDown = gamepad1.dpad_left;
        stepOnThePress("button/dpadLeft", dpadLeftIsDown, dpadLeftWasDown, -SMALL_STEP_TICKS_PER_SECOND);
        dpadLeftWasDown = dpadLeftIsDown;

        boolean rightBumper = gamepad1.right_bumper;
        Tracker.publish("button/rightBumper", rightBumper);
        if (rightBumper) {
            launcher.spinAt(targetTicksPerSecond);
        } else {
            launcher.spinAt(Launcher.STOPPED_TICKS_PER_SECOND);
        }

        double pullInSpeedFraction = gamepad1.right_trigger;
        double pushOutSpeedFraction = gamepad1.left_trigger;
        Tracker.publish("trigger/right", pullInSpeedFraction);
        Tracker.publish("trigger/left", pushOutSpeedFraction);
        double intakeSpeedFraction = pullInSpeedFraction - pushOutSpeedFraction;
        runTheIntakeAt(intakeSpeedFraction);

        double measuredTicksPerSecond = launcher.motor.getVelocity();
        Tracker.publish("launcher/proto_target_tps", targetTicksPerSecond);
        Tracker.printToDs("LaunchInProto: hold the right bumper to spin; the D-pad changes the target;");
        Tracker.printToDs("the triggers run the intake.");
        Tracker.printToDs("Target ticks/s: %.0f", targetTicksPerSecond);
        Tracker.printToDs("Measured ticks/s: %.0f", measuredTicksPerSecond);
        Tracker.endLoop();
    }

    // 'public' to match the parent class. 'public' allows access from any code.
    @Override
    public void stop() {
        launcher.spinAt(Launcher.STOPPED_TICKS_PER_SECOND);
        runTheIntakeAt(Intake.STOPPED_SPEED_FRACTION);
        Tracker.close();
    }

    /**
     * The launcher motor, by the name in {@link Constants}, with no windmill,
     * and the battery: the first voltage sensor, the Control Hub's own.
     */
    static Launcher launcherMotorAlone(HardwareMap map) {
        DcMotorEx launcherMotor = map.get(DcMotorEx.class, Constants.launcherName);
        VoltageSensor battery = map.voltageSensor.iterator().next();
        Launcher launcher = new Launcher(launcherMotor, battery);
        return launcher;
    }

    /** The intake motor, by the name in {@link Constants}, with no Gecko Wheel servos. */
    static DcMotor intakeMotorAlone(HardwareMap map) {
        DcMotor intakeMotor = map.get(DcMotor.class, Constants.intakeName);
        return intakeMotor;
    }

    /** The button logged, and the target stepped on the loop it goes down. */
    void stepOnThePress(String logKey, boolean isDown, boolean wasDown, double stepTicksPerSecond) {
        Tracker.publish(logKey, isDown);
        boolean justPressed = isDown && !wasDown;
        if (justPressed) {
            stepBy(stepTicksPerSecond);
        }
    }

    /** The target moved by a step, and kept from 50 ticks/s to 2500 ticks/s. */
    void stepBy(double stepTicksPerSecond) {
        double stepped = targetTicksPerSecond + stepTicksPerSecond;
        targetTicksPerSecond = Range.clip(stepped, SMALLEST_TARGET_TICKS_PER_SECOND,
                LARGEST_TARGET_TICKS_PER_SECOND);
    }

    /** The intake motor's speed, clipped to -1 to 1, and logged. */
    void runTheIntakeAt(double speedFraction) {
        double clippedSpeedFraction = Range.clip(speedFraction,
                Intake.FULL_OUT_SPEED_FRACTION, Intake.FULL_IN_SPEED_FRACTION);
        intakeMotor.setPower(clippedSpeedFraction);
        Tracker.publish("intake/speed", clippedSpeedFraction);
    }
}
