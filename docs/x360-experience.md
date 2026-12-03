# Xbox 360 Experience

An optional dashboard that takes the library's place and recreates the Xbox 360 dashboard as it
looked after the fall 2012 update (the last "Metro" dashboard). It is off by default. To turn it
on, tap **Xbox 360** on the side bar, just above Settings (along the bottom bar in portrait;
with a controller, it is in the Start menu). The dashboard opens at once. While it is on there is
no side bar (the 2012 dashboard had none): the **standard interface** tile on the dashboard's
settings channel turns it off, as does the Start menu with a controller (with Undo). The choice is kept between
sessions (`ui_look` preferences, key `x360_experience`). With it off, the app is as before, apart
from the switch on the side bar.

While it is on, **every screen of the app takes the 2012 look**, not only the dashboard: Settings,
the game sheet, profiles, content, controls, drivers, dialogs and the in-game menu (see
[Every screen](#every-screen)).

## What it recreates

- **Channels across the top**, lowercase, with the current one in white and the others in
  grey: `search · home · social · games · apps · settings`. Search sits left of home, where Bing was;
  games comes right after home and social, as in the 2012 order. TV, movies and music have no
  counterpart here and are left out.
- **The 2012 grid**: three tiles high and five wide (2011 had two by four), with a large tile on
  the left of the main channels and square, wide and tall tiles beside it. Laid out on a 1280×720
  reference canvas and scaled, so a 16:9 picture keeps the console's proportions; wider phones get
  a centred picture, portrait lays the same grid on its side.
- **Tiles**: flat green with a white glyph and a lowercase label, or a game's art with its title.
  The selected tile grows to 1.08×, lifts on a shadow, gets a white frame, a quick flash and a
  sheen in its corner.
- **A dark theme**: a charcoal gradient falling to near black, a faint light from the upper left,
  the player's name, line and picture in the top right corner of every channel.
- **Motion**: channels slide with a long settle and their columns trail slightly (parallax); the
  tiles fly in column by column when the dashboard appears; drilling into "my games & apps" zooms
  through, coming back settles the dashboard behind it.
- **Home** fills the grid with nine tiles, as the 2012 home did: the game you were playing in the
  big window at the top left, where the disc tile was; **my pins** and **recent** under it (the
  update renamed Quickplay to Recent and put My Pins just below that window); and beside it, where
  the console ran its five promotions and its Kinect tile, one of your games in a big spotlight (a
  different one each day), "my games & apps", three more of your games and updates & DLC. A short
  library leaves the app's own tiles (game folders, controller test, content) in the game slots.
- **Every channel full**: the 2012 update fitted nine to twelve tiles on each channel, so social,
  games, apps and settings use all five columns too.
- **Startup**: when the experience opens (each app start, and when it is turned on), streaks of
  green light cross a dark screen, meet in a line and the app's mark rises out of the glow before
  the tiles fly in. Any button or a tap skips it.
- **Sounds** (on by default; Settings → Interface → Xbox 360 Experience sounds, or the sounds tile on the settings channel), one
  for each kind of moment, each with a short room reverb, following the media volume:

  | Moment | Sound |
  | --- | --- |
  | The selection moves | A plucked tick |
  | Up onto the channel names | Two tiny high glints |
  | Nothing further that way | A soft, dull knock |
  | Changing channel | An airy swoosh, rising going right and falling going left |
  | Opening a tile (settings, apps…) | A rising pair of bell notes |
  | Going back | A falling pair |
  | Into "my games & apps", pins, recent, a game's sheet, the search keyboard | Air rushing in, then a bell |
  | Closing a panel or the keyboard, leaving the experience | Air falling away, a lower bell |
  | Pinning / unpinning | A rising sparkle / two falling notes |
  | Starting a game | Air and a tone climbing into a ringing chord |
  | Typing a search | A very short soft key |
  | The sounds switch | A click and two short notes |
  | New games found | Three bell notes climbing |
  | Startup | A chord that swells and brightens, with a bell at the flash |

## Adapted to the app

| Channel | Tiles |
| --- | --- |
| search | The search box (name or Title ID) and the matching games; before typing, your games |
| home | Last played game, my pins (favorites), recent, a big spotlight, my games & apps, three more games, updates & DLC |
| social | Who plays (profiles), sign in/switch/create, phone as controller, controller test, controls, time played, most played game, touch controls |
| games | Most played game, search, my games & apps, pins, recent, a collection (or game folders), install content, updates & DLC, three more games |
| apps | Updates & DLC, install content, GPU drivers, controls, touch controls, diagnostics, compare runs, user data, app updates, about, game folders, phone as controller, controller test |
| settings | System (Settings), preferences (Interface), profile, language, data & backup, game folders, GPU drivers, **standard interface** (turns the experience off), about, sounds on/off, app updates, controls, **turn off** (closes the app, as the console's tile switched it off) |

Pins are the library's favorites; "my games & apps" is the whole library with the filters on the
left (all games, pins, recent, each collection). Games start through the library's own launch flow
(`GameActions.play`: who plays, multi-XEX picks, content still on the disc) and its dialogs; X opens
the existing game sheet. Every other tile opens the app's existing screen, and Back returns to the
dashboard. The setup assistant still runs in the standard library (first run, or from About) and
the dashboard comes back when it closes.

## Every screen

The rest of the app follows the experience through its design system (`XdSkin` in
`ui/design/XdTheme.kt`), so each screen changes without being rewritten:

- **Colours**: the dashboard's dark greys, with the Xbox green for what is chosen or focused and
  white words on it; controller screens no longer take their colour from the game's cover.
- **Words**: Open Sans (standing in for Segoe), titles lighter; page names big, light and
  lowercase at the top left, as the 2012 pages wrote "system settings".
- **Square corners** everywhere (buttons, cards, covers, lists, menus), as Metro drew them.
- **No side bar**: the 2012 dashboard had none. Each screen has a back arrow by its name, which
  goes back to the dashboard where the screen has no other way back.
- **Lists of sections** (Settings, the game sheet…): the chosen line filled with the green.
- **The dashboard's grey backdrop** behind every page, a game's art only a faint wash over it.
- **Dialogs** as a band across the whole screen, and the button legend in lowercase.

The experience is turned off from the dashboard (settings channel → standard interface) or, with a
controller, from the Start menu.

## Controls

| | Controller | Touch |
| --- | --- | --- |
| Move | Stick or d-pad; past a channel's edge into the next | — |
| Channels | LB / RB; up to the channel names, then left/right | Swipe, or tap a name |
| Open | A | Tap (a game: tap to select, tap again to play) |
| Game sheet | X | Long press |
| Pin / unpin | Y | — (from the game sheet's favorite) |
| Back | B: to home, then the app's own "press again to leave" | Back |

The dashboard hides the system bars while it is on screen, as a console has none.

## Not included

No Microsoft logos, artwork, avatars, boot animation, sounds or fonts. The sounds are synthesized
in code (`X360Synth`, rendered once into the app's cache), the startup sequence is drawn in code
around the app's own mark, the type is Open Sans (SIL OFL, from the
designer of Segoe; `assets/font-licenses/OpenSans-OFL.txt`), the glyphs are the app's own icons, and
the social channel's figure is a plain mannequin holding the player's place.

## Code

`app/src/main/java/xendroid/compose/ui/x360/`: `X360Experience` (the preference), `X360Theme`
(colours, type, the 1280×720 metrics), `X360Grid` (pure controller movement, tested in
`X360GridTest`), `X360Model`, `X360Pages` (the channels' tiles), `X360Tiles`, `X360Dashboard`,
`X360GamesView`, `X360Startup`, `X360Synth` (tested in `X360SynthTest`) and `X360Sounds`.
`AppNavHost` swaps it in for the library and adds `settings/{section}`.
