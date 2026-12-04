# NetworkTables on the robot

AdvantageScope connects to the robot the way it connects to the simulator: live, over
NetworkTables 4, on port 5810. The server is `Nt4Server` in corbelsflightlog, plain Java with no
libraries, and it sends everything the flight log records under the same names the log uses.

## Turning it on

An OpMode calls `Tracker.serveLive()` after `initBefore()`, and every value the flight log records
from then on, and the last value of everything recorded before, goes out live. `Tracker.begin`
switches it off again for the next OpMode. The server itself starts on the first call and runs
until the Robot Controller app stops, so AdvantageScope stays connected from one run to the next.

**Live NetworkTables on/off**, under TeleOp on the Driver Station, is the switch. INIT says whether
it is on, and Start turns it the other way. The setting lasts until the Robot Controller app
restarts. Until the switch sets it, a lesson and a copy in `mytry` are live, through
`Tracker.serveLiveUnlessSwitchedOff()`, and StarterBot TeleOp, StarterBot Auto, Launcher Check,
LaunchInProto, 88888 TeleOp, 88888 Auto, Example TeleOp and Example Auto are not. Each OpMode that serves says on the Driver Station whether it is live.

**For practice only.** FTC rule R704 forbids third-party telemetry over Wi-Fi at competitions.
Before one, run the switch until it says off.

`example/NtCheckOpMode`, **NetworkTables check** on the Driver Station, turns it on unless the
switch has turned it off, and drives no wheels.

## Checking the server without touching the robot

`example/NtApiCheckOpMode`, **NetworkTables API check** on the Driver Station, records every type
the flight log has under `apicheck/`, some of them five levels down, and a few values that change
every loop. It drives no wheels and reads no gamepad. `NtApiCheck` reads it all back with WPILib's
own NetworkTables client and prints `ok` or `FAILED` for each check:

- each prefix, from `/apicheck/deep/a/b/c/d/` out to everything, announces exactly the topics under
  it, each with its type, and the 10 struct schemas are there;
- each fixed value reads back as recorded, including one recorded before the server started;
- the changing values move, and each is consistent with the loop count it came from;
- with `--runs 2`, a stopped and restarted OpMode is seen as a new run, counting from the start
  again.

On the robot, joined by USB:

```sh
adb forward tcp:5810 tcp:5810
./gradlew :TeamCode:ntApiCheck --args="--runs 2 --save received.txt"
```

Start the OpMode first, from the Driver Station or Panels' **OpModes Control**. When the checker
prints `Stop the OpMode and run it again`, stop it, then Initialize and Start. It ends with
`71 passed, 0 failed` and exits 0; any failure exits 1. Then pull the run's flight log and check it
holds every value the client was sent:

```sh
adb pull /sdcard/corbelsflightlog/NtApiCheckOpMode-<date>-<time>.wpilog
./gradlew :TeamCode:ntApiCheck --args="--log NtApiCheckOpMode-<date>-<time>.wpilog --against received.txt"
```

In the simulator, run `./gradlew :TeamCode:simRun --args="example.NtApiCheckOpMode"` in place of
the robot, with no `adb forward`; with one run it ends with `39 passed, 0 failed`.

## Connecting AdvantageScope to the robot

With the laptop on the robot's Wi-Fi:

- **AdvantageScope > Settings…**, and set **Robot Address** to `192.168.43.1`.
- **File > Connect to Robot > NetworkTables 4**.

## The robot test

Each step says what to see when it works.

- **Build and install.** Build the app and install it on the Control Hub as usual.
- **Run the check.** On the Driver Station choose **NetworkTables check** under TeleOp, then **INIT**
  and **▶**. The Driver Station shows `NetworkTables on, port 5810`, `AdvantageScope connections:
  0`, and the seconds counting up. If it shows `NetworkTables OFF`, the line above it says why.
- **Probe the server.** From the laptop on the robot's Wi-Fi, `curl -i http://192.168.43.1:5810/`
  prints `HTTP/1.1 200 OK`. This is the request AdvantageScope sends before it connects.
- **Connect AdvantageScope**, as above. The window title changes to `192.168.43.1`, the Driver
  Station shows `AdvantageScope connections: 2` (NetworkTables 4.1 opens a second connection for
  its clock), and `ntcheck/` appears in the list of fields.
- **Watch it move.** Drag `ntcheck/sine` onto a **Line Graph**: a wave, one cycle every 4 s,
  matching the `sine` value on the Driver Station. Push the left stick forward and
  `ntcheck/leftY` goes to 1. Hold A and `ntcheck/a` goes true and `ntcheck/word` reads `A held`.
- **See the robot.** Add a **2D Field**, choose this season's field and drag `Robot/Pose` onto it.
  Push the robot by hand and it moves on the field.
- **Reconnect.** Stop the OpMode and start it again. AdvantageScope stays connected, and the values
  start again from 0 seconds.
- **The log matches.** Pull the run's flight log from `http://192.168.43.1:8080/corbelsflightlog`
  and open it in AdvantageScope. `ntcheck/sine` and the rest hold what was seen live.
- **Loop time.** With AdvantageScope connected, the Driver Station's loop time stays where it was
  before connecting; graph `loop/period_ms` live to see it.

## What to record

For each step, whether it did what it says. And, from `adb shell getprop ro.product.cpu.abilist`,
what the Control Hub reports, which settles a question native ntcore raised and this server does not
depend on.
