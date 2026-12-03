# Xbox 360 Experience

An optional dashboard that takes the library's place and recreates the Xbox 360 dashboard as it
looked after the fall 2012 update (the last "Metro" dashboard). It is off by default:
**Settings → Interface → Xbox 360 Experience**. The choice is kept between sessions
(`ui_look` preferences, key `x360_experience`). With it off, the app is exactly as before.

## What it recreates

- **Channels across the top**, lowercase, with the current one in charcoal and the others in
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
- **The default theme**: a pale grey gradient lit from the upper left, the player's name, line and
  picture in the top right corner of every channel.
- **Motion**: channels slide with a long settle and their columns trail slightly (parallax); the
  tiles fly in column by column when the dashboard appears; drilling into "my games & apps" zooms
  through, coming back settles the dashboard behind it.
- **Home** follows the 2012 home: the game you were playing in the large tile, **my pins** and
  **recent** under it (the update renamed Quickplay to Recent and added pinning), more of your
  games, "my games & apps", and a tall spotlight tile on the right.

## Adapted to the app

| Channel | Tiles |
| --- | --- |
| search | The search box (name or Title ID) and the matching games; before typing, your games |
| home | Last played game, my pins (favorites), recent, two more games, my games & apps, game folders, search, spotlight, updates & DLC |
| social | Who plays (profiles), sign in/switch/create, phone as controller, controller test, controls |
| games | Most played game, search, my games & apps, pins, recent, a collection (or game folders), install content, updates & DLC, three more games |
| apps | Updates & DLC, install content, GPU drivers, controls, touch controls, diagnostics, compare runs, user data, app updates, about |
| settings | System (Settings), preferences (Interface), profile, language, data & backup, game folders, GPU drivers, **standard interface** (turns the experience off), about |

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

No Microsoft logos, artwork, avatars, sounds or fonts. The type is Open Sans (SIL OFL, from the
designer of Segoe; `assets/font-licenses/OpenSans-OFL.txt`), the glyphs are the app's own icons, and
the social channel's figure is a plain mannequin holding the player's place.

## Code

`app/src/main/java/xendroid/compose/ui/x360/`: `X360Experience` (the preference), `X360Theme`
(colours, type, the 1280×720 metrics), `X360Grid` (pure controller movement, tested in
`X360GridTest`), `X360Model`, `X360Pages` (the channels' tiles), `X360Tiles`, `X360Dashboard`,
`X360GamesView`. `AppNavHost` swaps it in for the library and adds `settings/{section}`.
