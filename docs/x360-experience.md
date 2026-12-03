# Xbox 360 Experience

An optional dashboard that takes the library's place and recreates the Xbox 360 dashboard as it
looked after the fall 2012 update (the last "Metro" dashboard). It is off by default. To turn it
on, tap **Xbox 360** on the side bar, just above Settings (along the bottom bar in portrait;
with a controller, it is in the Start menu). The dashboard opens at once. Its light is lit while
the experience is on; tapping it again turns it off, with Undo. Inside the dashboard, the
**standard interface** tile on the settings channel turns it off too. The choice is kept between
sessions (`ui_look` preferences, key `x360_experience`). With it off, the app is as before, apart
from the switch on the side bar.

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
- **Home** keeps to the 2012 essentials and stays uncluttered: the game you were playing in the
  big window, **my pins** and **recent** under it (the update renamed Quickplay to Recent and put
  My Pins just below that window), and beside it, where the console ran its promotions, "my games &
  apps" and one of your games in the spotlight. Five tiles; the rest is on the other channels.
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
| home | Last played game, my pins (favorites), recent, my games & apps, spotlight |
| social | Who plays (profiles), sign in/switch/create, phone as controller, controller test, controls |
| games | Most played game, search, my games & apps, pins, recent, a collection (or game folders), install content, updates & DLC, three more games |
| apps | Updates & DLC, install content, GPU drivers, controls, touch controls, diagnostics, compare runs, user data, app updates, about |
| settings | System (Settings), preferences (Interface), profile, language, data & backup, game folders, GPU drivers, **standard interface** (turns the experience off), about, sounds on/off |

Pins are the library's favorites; "my games & apps" is the whole library with the filters on the
left (all games, pins, recent, each collection). Games start through the library's own launch flow
(`GameActions.play`: who plays, multi-XEX picks, content still on the disc) and its dialogs; X opens
the existing game sheet. Every other tile opens the app's existing screen, and Back returns to the
dashboard. The setup assistant still runs in the standard library (first run, or from About) and
the dashboard comes back when it closes.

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
