THREE CROWNS - the Unstable SMP saga mod
========================================

HOW TO BUILD IT (free, no installs)
1. Go to github.com and make a NEW repository (any name).
2. Upload everything inside this folder (including the hidden ".github" folder) to it.
   Easiest: on the repo page click "Add file" > "Upload files" and drag the whole folder contents in.
3. Click the "Actions" tab. The "build" job starts by itself. Wait about 3 minutes for a green check.
   (If it does not start: Actions > build > "Run workflow".)
4. Open the finished run, scroll to "Artifacts", download "three-crowns-mod", unzip it.
5. Put the .jar (NOT the one with "sources" in the name) into your mods folder, together with
   Fabric API, VexBot, and the Unstable Kingdoms mod. Minecraft 1.21.11 with Fabric.

HOW TO PLAY (singleplayer)
  /crown start         begin the story (peace -> tension -> split -> coronation -> wars -> surrender)
  /crown status        phase and how many soldiers each side has left
  /crown tp zam        go to a place: zam, council, cinder, clown, end
  /crown phase <name>  jump to a phase: peace, tension, split, coronation, war_nether, war_end, surrender, done
  /crown stop          pause the story and remove the bots

THE STORY
  Peace -> Tension -> Split (you take the Overworld side at Zam empire) -> Coronation at Zam empire ->
  War 1 vs Clown Pierce's Nether army -> War 2 vs Spoke's End army -> surrender at Northern Council HQ.
  400 bots exist in the story (Overworld 160, Nether 130, End 110). Only about 48 are real at a time,
  near you. The rest are counted in the background so your game does not lag.

EASY SETTINGS: top of Story.java (times, bot limit). PLACES: Places.java. KITS: Faction.java.
