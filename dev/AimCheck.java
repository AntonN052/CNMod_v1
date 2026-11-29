// Check of AimMath, the angle maths behind the aim sound and the camera lock. No Minecraft needed.
import com.example.client.etherwarp.*;

public class AimCheck {
	static int failures = 0;

	static void expect(boolean ok, String what) {
		if (!ok) {
			failures++;
		}
		System.out.println((ok ? "OK    " : "FAIL  ") + what);
	}

	public static void main(String[] args) {
		double ty = -127.2, tp = -19.5, tol = 0.30;
		expect(Math.abs(AimMath.offBy(ty, tp, ty, tp)) < 1e-6, "no difference at the target");
		expect(Math.abs(AimMath.offBy(0.1 + ty, tp, ty, tp) - 0.1 * Math.cos(Math.toRadians(tp))) < 1e-3, "0.1 degree of yaw is a smaller angle at pitch -19.5");

		// Mouse units: 1 unit = 0.15 degrees. Moving the yaw toward the target is "not at the best angle yet".
		double y = ty - 0.2; // 0.2 degrees (about 0.19 real) short of the target, inside the tolerance
		expect(!AimMath.atBestAngle(y, tp, +1, 0, ty, tp, tol), "moving toward the target inside the window: keep going");
		expect(AimMath.atBestAngle(ty, tp, +1, 0, ty, tp, tol), "at the target, moving away: freeze");
		expect(AimMath.atBestAngle(ty, tp, 0, -3, ty, tp, tol), "at the target, moving in pitch: freeze");
		expect(!AimMath.atBestAngle(ty - 2, tp, -1, 0, ty, tp, tol), "outside the window moving away: not a freeze");
		expect(!AimMath.atBestAngle(ty - 2, tp, +1, 0, ty, tp, tol), "outside the window moving toward: not a freeze");
		expect(AimMath.atBestAngle(ty + 0.1, tp, +1, 0, ty, tp, tol), "inside the window past the target moving away: freeze");

		// Simulate a sweep through the window one mouse event at a time: the camera must stop within 0.5 step of the
		// closest point, and always inside the tolerance.
		for (double step : new double[] {0.15, 0.6, 1.5}) {
			double yaw = ty - 3.037;
			boolean frozen = false;
			while (yaw < ty + 3) {
				if (AimMath.atBestAngle(yaw, tp, step / AimMath.MOUSE_DEGREES_PER_UNIT, 0, ty, tp, tol)) {
					frozen = true;
					break;
				}
				yaw += step;
			}
			double off = AimMath.offBy(yaw, tp, ty, tp);
			expect(frozen && off <= tol && off <= step * 1.01, "sweep with " + step + " degree events: frozen " + frozen + " at " + String.format("%.3f", off) + " degrees off");
		}
		expect(!AimMath.movedFurtherThan(0, 0, 0, 12, 0, 0, 12), "exactly 12 blocks away is not further than 12");
		expect(AimMath.movedFurtherThan(0, 0, 0, 12.1, 0, 0, 12), "12.1 blocks away is further than 12");
		expect(AimMath.movedFurtherThan(0, 0, 0, 8, 8, 8, 12), "diagonal (13.9 blocks) counts as straight-line distance");
		expect(!AimMath.movedFurtherThan(5, 70, 5, 7, 70, 6, 12), "standing nearly still never releases");
		System.out.println(failures == 0 ? "ALL OK" : failures + " FAILURE(S)");
		System.exit(failures == 0 ? 0 : 1);
	}
}
