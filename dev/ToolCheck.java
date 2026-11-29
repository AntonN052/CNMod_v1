// Check of the Metal Detector tool counting (ToolMessages, ToolTracker). No Minecraft needed.
import com.example.client.etherwarp.*;

public class ToolCheck {
	static int failures = 0;

	static void expect(boolean ok, String what) {
		if (!ok) {
			failures++;
		}
		System.out.println((ok ? "OK    " : "FAIL  ") + what);
	}

	public static void main(String[] args) {
		expect(ToolMessages.parse("You found Scavenged Emerald Hammer with your Metal Detector!").orElse("").equals("Emerald Hammer"), "parses Emerald Hammer");
		expect(ToolMessages.parse("\u00a7aYou found \u00a7bScavenged Diamond Axe\u00a7a with your Metal Detector!").orElse("").equals("Diamond Axe"), "parses with colour codes");
		expect(ToolMessages.parse("[MVP+] Bob: You found Scavenged Lapis Sword with your Metal Detector!").isEmpty(), "ignores a player's chat line");
		expect(ToolMessages.parse("You found a Scavenged thing").isEmpty(), "ignores other 'You found' lines");
		expect(ToolMessages.parse(null).isEmpty() && ToolMessages.parse("").isEmpty(), "ignores null and empty");

		ToolTracker t = new ToolTracker();
		String[] four = {
			"You found Scavenged Emerald Hammer with your Metal Detector!",
			"You found Scavenged Diamond Axe with your Metal Detector!",
			"You found Scavenged Golden Hammer with your Metal Detector!",
			"You found Scavenged Lapis Sword with your Metal Detector!"};
		expect(!t.onChatLine(four[0]) && !t.onChatLine(four[1]) && !t.onChatLine(four[2]), "no alert for 1, 2 and 3 tools");
		expect(t.onChatLine(four[3]), "alert on the 4th different tool");
		expect(t.count() == 0, "counting starts over after the alert");

		t = new ToolTracker();
		t.onChatLine(four[0]);
		t.onChatLine(four[0]);
		t.onChatLine(four[0]);
		expect(t.count() == 1, "the same tool three times counts once");
		t.onChatLine(four[1]);
		t.onChatLine(four[1].toUpperCase());
		expect(t.count() == 2, "the same tool in other letter case counts once");
		t.onChatLine(four[2]);
		expect(!t.onChatLine(four[2]), "no alert while only 3 different tools have been found, however many lines");
		expect(t.onChatLine(four[3]), "alert when the 4th different one finally arrives");

		t = new ToolTracker();
		t.onChatLine(four[0]);
		t.reset();
		expect(t.count() == 0, "reset forgets everything");
		System.out.println(failures == 0 ? "ALL OK" : failures + " FAILURE(S)");
		System.exit(failures == 0 ? 0 : 1);
	}
}
