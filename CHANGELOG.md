# Changelog

## 0.7.0: villages have names and ranks

For Minecraft **26.2**, **26.3** and **1.21.1**, on Fabric and NeoForge. Worlds from 0.6.0 and older load as they are.

### New
- **Villages have names.** Every village with a bell gets a made-up name by its type (plains, desert, savanna, snow, taiga,
  jungle, swamp), and villages close to each other get different ones. Each player reads it in their own language.
- **Rename your village.** Sign a name tag on an anvil, sneak and right-click the village's bell. The owner of the bell and
  its council may, once in 7 days of the game; the tag is spent. The villagers take the name to their next bell, and a
  cracked bell remembers it: its tooltip says whose bell it is. Settings are under Village names. For operators:
  `/fairtrade village name`, `... name <name>`, `... name reset`.
- **You see where you are.** Come to a village and its name shows at the top of the screen for a few seconds, once a visit.
  Server settings `villages.announce`, `villages.title_radius` and `villages.title_minutes`; each player turns it off for
  themselves with `client.village_titles`. Without the mod on the client the name shows over the hotbar.
- **Names everywhere.** The union tablet (its Villages page, its sheet in the hand and the compass), the ledger's village
  page, the market board, the elder's slate and Jade on a bell call a village by its name, not by the bell's coordinates.
- **The village speaks by its name.** Rallies, boycotts, petitions, thanks, gifts, the golem's warning, a new elder and your
  standing name the village and say where it is. A map made at a market board is the map of that village.
- **Villages have ranks:** hamlet, village, market village, town. A village grows by its people and their shops: a market
  village needs 12 grown-ups and real shops of five trades with a church among them, a town 20 grown-ups, eight trades,
  four stores, laws at the bell, a market board and a week without a rally. With anybody locked up or in a boat it stays a
  village. It rises at once and falls only after three days below (`ranks.fall_days`), one rank at a time. Ranks change no
  prices.
- **What a rank gives.** To a village a wandering trader comes on market days more often; to a market village every second
  market day for sure, and for the New Year it puts up a huge fir, as rich villages do. A new rank is celebrated: the bell
  rings three times, fireworks go up and the new title shows. Settings are under Village ranks (`ranks.perks`,
  `ranks.fireworks`).
- **Town fairs.** On the last day of the month two traders with rare goods come to a town's bell until evening: golden
  apples, bottles o' enchanting, a trident, an armor trim and more. Fireworks at noon. The bell has to keep the calendar; the
  wall calendar, the market board and the ledger show the day. Setting `ranks.fair`.
- **Five advancements:** for naming a village, for being one of the villagers' own in a Village, a Market village and a Town,
  and a hidden one.
- **The ledger says what to build next.** Its village page shows the rank and a list for the next one: what is there and
  what is missing. The rank stands by the name on the title, the tablet, the board, the elder's slate and Jade. The guide
  has a chapter on names and ranks.
- **Banned words for servers.** `villages.banned_words` in `config/fairtrade.json` (empty by default), then `/fairtrade
  reload`: nobody names a village with them, also inside other words, spaced out or with look-alike letters. A name
  given before shows as the made-up one.
- **For datapacks:** `data/<namespace>/fairtrade/village_names.json` says how many names a type of village has; the names are
  in the lang files, `fairtrade.village.name.<type>.<number>`. The ranks are in
  `data/<namespace>/fairtrade/village_ranks/`: what each asks for and gives, and a pack can add its own. A town's
  fair is `data/<namespace>/fairtrade/fairs/town.json`, its offers are written as a holiday's.
- **The singing fish.** A fish on a wooden plaque with a red button. Press it: the fish turns its head out from the board,
  opens its mouth in time with the notes, beats its tail and sings one of eleven songs of its own with a little band of
  note block sounds. Sneak and press for the next song. A redstone signal starts it too, and a comparator reads the song's
  number while it sings.
- **Two kinds of fish.** The crafted one (planks, a button, a note block and a cod, a salmon, a tropical fish or a
  pufferfish) is that very fish, the game's own, hung side on: it flops, shakes its head with the notes and beats its
  tail, and the pufferfish puffs up in the chorus. It knows one song, and a song costs it 3 charges. The deluxe fish,
  carved and painted, with a mouth that opens, sings every song. Only a master fisherman sells it, now and then a golden
  one.
- **The fish lives in the village.** Villagers come to listen and dance; after too many songs in a day they grumble
  instead. At night it wakes the villagers around, and the union holds it against whoever pressed the button (or hung
  the fish, for redstone). Cats come, sit down in front and watch till the song ends. Villagers asleep don't get up to
  dance. On the New Year it sings a holiday song and wears a hat.
- **Every fish has a homeland.** The cod sings fado with a guitar, the salmon a jig on a flute and a drone, the
  tropical fish a calypso on xylophones and a cowbell, the pufferfish a lantern song on a banjo and flute, the golden
  fish a lantern tune on bells. Each has a song of its homeland (a crafted fish sings just that one), and plays the
  other songs with its own band.
- **The village protests.** A fish that woke the village three nights gets a protest the next day: the villagers come
  out with placards of the fish crossed out and chant at it. Take it down and they cheer. An advancement for its owner.
- **Fish sing together.** Fish near one you press sing along, each in its own voice (a fifth up, an octave down...).
  Three at once earn an advancement.
- **Favourite songs.** Every villager has one: it cheers when it plays and warms to whoever pressed the button. Now and
  then a villager asks for its song; play it and it is truly glad.
- **Weather, alarm, honey.** In the rain the fish sings slower and lower, in a thunderstorm off key. Click it with a clock
  and it sings at sunrise: the villagers whose favourite it is start the day rested, the rest grumble. After many songs
  it goes hoarse and coughs; a honey bottle cures it.
- **Sheet music.** Four new songs a deluxe fish only learns from a sheet: master fishermen sell one, and so do
  wandering traders on market days. A villager's favourite may be one of them.
- **Village radio.** Click a fish with a lightning rod: it is a radio station, and every fish within 48 blocks sings
  along with it.
- **Fans and haters.** Some villagers love singing fish: they come from farther, dance even when the rest are fed up,
  never protest. Some hate them: they grumble at every song and are the first at a protest.
- **The union's anthem.** When the union thanks you at the bell, a fish nearby strikes up the anthem, and you get its
  sheet.
- **Quiet nights.** A new switch on the bell's laws screen: a fish that wakes the village at night costs whoever started
  it a fine in emeralds and counts double against them.
- **Fame and tours.** A fish earns fame with every song it finishes, more with many dancers, the hit of the week and Fish
  Day. Fame makes it Local, Regional, a Star, a Legend: a higher rank is heard from farther and
  has more listeners. A song sung in a new village (another bell) is a tour stop with a bonus. Advancements for three
  towns and for a legend.
- **The hit of the week.** Every few days one song of the mod's is the hit: it is marked when you switch songs, heard from
  farther and earns more fame. The hit changes and never repeats twice in a row.
- **Fish Day.** Once a week, around midday, every fish that has not sung yet sings the hit of the week by itself, and the village gathers.
- **The wall band.** A drummer crab, a bass frog and a cymbal turtle: hang them on a wall near a singing fish, and when it
  sings they play along, each its own part, and move to the beat. Click one for a single hit. Three recipes.
- **The composer.** Craft a blank sheet of music (paper, black dye, a feather) and right-click it in the air: a piano roll
  opens. Write a song of up to 64 steps, listen to it, name it and save it on the sheet. A deluxe fish learns it like any
  sheet (up to 6 songs of its own) and sings it. Everything is checked on the server.
- **The Stalefish.** Hang a legendary singing fish over a lit campfire: in a game day it dries into the Stalefish, a
  dried cod in round glasses. It sings no more, it plays chess. Click it: you are white, it answers move by move and
  comments on the game ("Evaluation +1.3 in my favour"). Full rules: castling, en passant, promotion, mate, stalemate,
  draws. The game runs on the server, every move is checked. Beat it for an advancement. Its strength, the rank and the
  drying time are in the settings. `/fairtrade fish stalefish` dries the nearest fish at once.
- **Mewtens.** A ginger cat that comes up to the Stalefish's board takes your game over: it gets a name, plays your
  moves far better than the fish and makes remarks, while the fish panics. You can't move while it plays; when it
  walks off, the game is yours again. Its win is its own: a joke advancement, not the grandmaster's. It sits down at
  the table to play; tempt it with raw fish to take the game back.
- **The chess table.** The Stalefish plays at a chess table set near it (crafted from planks, sticks and black and
  white wool). The board on the table shows the game in 3D to everyone around, and the pieces slide as they move.
  On the chess screen the pieces slide too, the fish takes a moment before its answer, and the fish and the cat have
  faces that talk and blink.
- **More real chess with the Stalefish.** A pawn at the far end becomes the piece you pick, not always a queen. You
  can offer the fish a draw: it agrees only when it is losing. A ginger cat that loses sweeps the pieces off the table,
  all but the kings.
- **Chess fixes.** The chess screen no longer opens again by itself after you close it while the fish or the cat is
  moving. A move made too far from the board is taken back with a message instead of hanging the board. A cat no
  longer stays sitting at the board after its player leaves, and plays one game at a time. When the Stalefish is taken
  down mid-game, the game ends instead of waiting for it. A game nobody moves in no longer keeps the table from other
  players for ever.
- **`/fairtrade fish protest`.** For operators: the villagers near the nearest singing fish come out against it now
  (`stop` ends it). The test zone has a wall band and blank sheets too.
- **A test zone.** `/fairtrade demo fish` builds every fish, a flat one, a named one, villagers, cats, a fish the
  village is sick of and one they protest against.
- **It runs on a battery.** 30 songs, then it only twitches; low, it sings slower and lower. Redstone dust charges it.
  Name it on an anvil and it says its name when it sings. Advancements for the first song, for fifty and for a protest.
  Settings are under Singing fish. Songs are datapack files: `data/<namespace>/fairtrade/fish_songs/`.
- **Your own songs.** Put Note Block Studio songs (.nbs) in `config/fairtrade/fish_songs/` of the game or the server and
  run /reload: deluxe fish sing them too. The server plays the notes, so everyone around hears them. Up to 5 minutes and
  1 MB a song (settings).

### Fixed
- **1.21.1: a village's bell taken down remembers its village again.** It came out as a plain bell: no cracks, no laws, no
  owner.
- **1.21.1: a boat and a minecart remember who put them down**, so the village knows whom to blame for a child shut in one.
- The settings screen cut a list longer than 256 characters when saved.
- **1.21.1: papers and showcases look like themselves.** A petition and the order and repair tickets are no longer plain
  paper in the inventory, in the hand and in the advancements' icons, and each of the 13 showcases shows its own trade's
  goods, as on 26.x. Papers made before the update keep the plain look until the mod writes them anew.

## 0.6.0: New Year in the village, and a union tablet alive in your hand

For Minecraft **26.2**, **26.3** and **1.21.1**, on Fabric and NeoForge. Worlds from 0.5.1 and older load as they are.

### New
- **Repeated cures.** The first cure earns the usual discount. Cure the same villager again within three game days
  and that villager suspends your cure discount and adds 10% of the base price for three days. The local union records
  one temporary grievance point. Another repeat restarts the timer. Each healer has a separate timer with each villager.
  After a repeat, for good, only one cure's worth of that villager's gratitude counts for your prices, so curing it
  over and over stacks no more discount (`pricing.repeat_cure_gratitude`, 25).
  Settings are under Pricing and Rallies. Existing worlds start tracking cures after the update.
  Thanks to Autismtic for the idea.
- **New Year in every village.** From December 20 to January 7, by the server's real date, every villager trades 10%
  cheaper (the price floor still holds), greets everyone but an outcast (a stranger too, with a nod) with holiday
  words and a spark of fireworks, and at noon the village bell rings and fireworks go up over it, once a day, when a
  player is near and never under a roof. A player joining the world on a holiday reads about it in chat. The trade
  screen shows "Holiday", and so does the inspect report.
- **Holiday hats.** On a holiday, villagers wear a holiday hat, drawn by the client only (the setting
  `client.holiday_hats` turns it off). Their own hat or hood goes under it for the time, so nothing sticks out, while
  a mask, glasses, a monocle, an eye patch, a band or a collar stay. Off the holiday, villagers look as always.
- **Holiday gifts.** Once a holiday in every village, its elder (any villager, in a village without one) hands a player it
  knows a wrapped gift when it greets them. The better the village knows you, the better the gift: cookies and bread
  for an acquaintance, then fireworks and emeralds, a cake, and an enchanted book for a keeper. Right-click it in hand
  to unwrap. What is inside is a loot table per trust step, named in the holiday's file (`gifts`). Who got which
  village's gift is kept in the world; next year's holiday gives again. Setting `holidays.gifts`.
- **Holiday fair.** Once a day on a holiday, in the morning, two fair traders in holiday hats come to a village's
  bell when a player is near (not in the fair's last hour) and leave in the evening. Each sells what a wandering trader does, one thing swapped for a
  rare offer for emeralds. New Year: a totem of undying (65 emeralds, a stack and one more) and a mending book (one each a fair), a heart of the sea, a
  music disc, sea lanterns and a stack of rockets. Offers and prices are in the holiday's file (`fair`). Ordinary
  wandering traders are left as they are. Settings: on or off, how many traders, the hours.
- **Garlands.** On a holiday a garland with blinking lights hangs at every shop. A shop with a sign on a wall gets it
  along the front, from the sign each way (3 blocks, `holidays.garland_reach`), stopping at a corner, a window or a
  door, so it is seen from the street. Without one it hangs under the roof over the workstation, or round the
  workstation where there is none, never into a wall. Only drawn, nothing is placed, so nothing is left after the
  holiday. Settings `holidays.garlands` and, for your own game, `client.holiday_garlands`.
- **New models by martyr_1.** The ledger is a real book in the hand and the union tablet a clipboard with papers. The
  calendar hangs on a wall with one of four pictures, or stands on a floor or a counter. The market board can hang on a
  wall too.
- **They move in the hand.** The ledger opens before its screen, turns a page now and then and closes
  after; the tablet's papers flip. Setting `client.hand_animations`; off, the screen opens right away. A right
  click brings them up without the hand's swing and dip.
- **Others see what you are busy with.** Players near you see you hold the union tablet up before your face, read
  the ledger open in your hands, and reach up to a fir as you dress it; you see yourself so in third person. The
  server tells the players who have the mod. Off with `client.hand_animations` (for what you see).
- **The union tablet holds papers.** Right-click a paper onto it in the inventory, as with a bundle: labor contracts, work
  schedules, petitions, order and repair tickets, the note, maps and plain paper (the item tag
  `fairtrade:tablet_sheets`). It holds one paper on two pins (`rallies.tablet_sheets`), four with the big clip. A
  right-click with an empty cursor takes the
  top one off. The top one shows on the tablet and works as if it were in your hand: a contract hires, a schedule opens,
  a petition or a ticket is read. Sneak and right-click to turn it over; the union's sheet is always among the sheets.
- **The union tablet is alive in your hand.** Take it up and its sheet is drawn on the item itself: the
  week, how you stand with the village, its mood, the day of a rally. It keeps up while you hold it
  (`rallies.tablet_live_seconds`). Right-click: it comes up before your eyes, turns on its side, and you read it and
  click on it right there, in the light of the world; it leans a little after the mouse, and a page turned goes over
  the clip and stays thrown back over it, round the board's edge: a sheet for each page before, and back on the first
  page they all fold back open. All the paper is warm parchment, not grey-white: the ledger's turning pages and edges, the tablet's sheets and their backs. Being hurt puts it down. A paper on top shows its own words there, and a map its picture.
- **The blueprint in the ledger in your hand.** While a blueprint's ghost is shown, the ledger in your hand (best in
  the off hand, blocks in the other) lies open low before your eyes, your hand holding it under the spine. The left
  page has the plan of the layer you are building, north up: blocks in place pale, missing ones in their colors, wrong
  ones red, you a dark dot. The right page lists what that layer still needs, and the page turns when the ghost goes
  to another layer. The book lives in the hand: it breathes, sways with your steps and dips when the other hand puts a
  block down; now and then, while you stand still, your character lets it sink as the hand tires, brings it closer,
  half shuts it and opens it again, turns it over to the cover, riffles the pages, takes a better grip, checks the
  plan against the materials, squares the sheets or tilts it to the light (setting `client.ledger_fidgets`). Setting
  `client.blueprint_in_hand`.
- **The ledger comes up to your eyes.** Opened from the hand, the ledger is lifted before your eyes, opening on the
  way, and everything is printed right on its pages: text, items and slots, the arrows, cloth bookmarks for the tabs
  and a photo of each profession and villager, painted from their own looks (resource packs and other mods'
  professions too). The world stays in full view round the book. Point and click on the pages as on a screen; a page
  turned curls over the spine, and when you close the book it goes back down into your hand and shuts there. In third
  person or with hand animations off, the ledger is the flat screen as before. Setting `client.ledger_raised`.
- **Modules for the union tablet.** Crafted, and put on and taken off in the inventory with a right-click, as papers are;
  one of each on a tablet. Or in the modules screen: press U with the tablet in your hand (or "Modules" on its sheet).
  The tablet comes up before your eyes with a socket for each kind of module round it and a dotted line to where that
  module sits on the frame; click or drag a module from the strip below to put it on, click a socket to take it off.
  A second lamp takes the first one's place, redstone dropped on the tablet feeds the lamp, and the socket under the
  mouse says what it does. The panels come in once the tablet is up before your eyes. The key can be changed in Controls. Your hand supports the tablet. Its wooden frame holds the lamp, compass,
  clip and stamp. The bell is a little 3D bell on a short chain at the frame's edge: it always hangs towards the
  ground, along the frame when you read the tablet and under it when you tilt it, swings a little as you walk, turn
  and move, and settles. The map has its own page.
  - *Glowstone lamp*: a dim light, for ever. *Redstone lamp*: a bright one on redstone dust (right-click it on, 10 minutes
    a dust, up to 8); it burns only in a hand and in the dark. There is room for one lamp.
  - *Bell*: rings and swings hard when the village near you gets angrier. *Compass*: its needle points to the bell, and far from one to
    the nearest village that knows you. *Map*: a page with the village seen from above, like a vanilla map, filling the
    page: drag it to move it, right-click or turn the wheel to bring it nearer where the mouse is; a shop's house (its
    room or stall round the workstation, to the walls) is outlined in yellow while the mouse is on it or on its sign, with who
    works there and how far (a villager kept in a boat, who never reaches its workstation, is there too; the farmer's sign
    is a new ear of wheat with its awns, the old one looked like a fir). Close the tablet on the map page, and the tablet in your hand
    keeps showing the map round you as you walk. On the frame it is a rolled map in 3D held by copper clamps on the
    bottom end: copper knobs, brass straps, a patch of land and of sea, a red ribbon.
  - *Bell antenna* (lightning rod, amethyst shard, redstone): a copper mast in 3D at the top right corner, a
    faintly glowing amethyst at its tip; it lies folded along the top edge while you hold the tablet, unfolds with a
    spring as you raise it to read, and sways a little as you walk. Read the tablet once by a village's bell and it keeps
    hearing that bell from afar, even when the village isn't loaded. Its affairs, the rally news and the map reach
    you anywhere in that world (`rallies.tablet_link_range`, 0 for no limit). Without it the tablet still reads only
    the bell within 64 blocks.
  - *Big clip*: 3 papers more, held by its plate instead of the pins. Papers already on a tablet stay when it holds
    fewer (the clip taken off, the setting lowered): only no new ones go on until there is room. A settings file of a
    0.6.0 test build with the old numbers, 7 and 9, gets the new ones; numbers set by hand stay. *Ender seal* (emerald, ender pearl,
    ink sac; an obsidian seal with a pearl on the frame): a petition comes onto the tablet by itself, and you can sign
    or refuse it from anywhere, even when the village isn't loaded.
- **Firs to dress.** Three firs: a little one in a pot (one block), a fir (two blocks) and a big fir for the village
  square (four blocks), crafted from spruce leaves: fluffy spruces of drooping branches with snow on them.
  Right-click one (or Shift+right-click) to dress it: the camera leaves your eyes and comes to stand before the fir,
  and the places on its branches light up. Your ornaments lie in a strip below: pick one, or drag it, and click a
  lit place to hang it; click it again to take it back; the star goes on the top. Drag the mouse to walk round the
  fir, the wheel brings it nearer, Esc brings the camera back. The ornaments hang round the fir in the world, seen
  by everyone, and drop when it is broken. Ornaments (red, gold, blue and silver baubles, a candy cane, the star)
  are solid and hang still: a round bauble looks round from every side, the cane shows its crook, the star is a
  star from wherever you look. Two garlands, fir lights that shine in the dark and gold tinsel, each wrap a whole
  tier, and both can go round the same tier, the lights above the tinsel. A fir with lights or the star on it lights
  up the room like a lamp (`holidays.fir_light`, 12; 0 for no light). Ornaments are found, not crafted: in
  stockings and in the elder's holiday gifts, the star and the garlands more often among those who are one of the
  village. On the New Year about every other wandering trader also sells a couple of them for emeralds, at the top
  of its list (the holiday file's `wares`).
- **A huge fir in rich villages.** On the New Year a rich village puts up a huge fir, eight blocks tall, by its bell
  when a player is near: on free level bare ground (earth, grass, sand or snow; never a street, a field or anything
  built), dressed with the star,
  lights, tinsel and baubles, and shining at night. Its ornaments are the village's and stay on, but you can hang
  your own on the free places. It can't be broken but in creative. After January 7 it goes (your own ornaments
  drop) and comes back next New Year. There is one in the creative tab, but no recipe. Settings
  `holidays.village_fir` and `holidays.village_fir_radius` (how far from the bell it may stand, 12).
- **Holiday stockings.** A stocking (red and white wool, string, a gold ingot) hangs on a wall. Every 3 days of the world
  (`holidays.stocking_days`, 0 for never; days slept or skipped with `/time add` count), all year, a small gift turns up in it: sweets, berries, fireworks,
  snowballs, candles, a lantern, an emerald or two, now and then a name tag or a cake, or an ornament for the fir.
  Right-click to take it. What can come is the loot table `fairtrade:holiday/stocking`. The stocking's legs and foot no longer flicker where they met at the ankle.
- **The union tablet needs light.** It is as dark as the place you stand in: in a cave you can't read it without a lamp on
  it. Setting `rallies.tablet_needs_light`; the rest of the modules' numbers are beside it.
- **The union tablet's pages are paper now**, drawn in pencil and ink under the clip instead of a green chalk board. With
  `client.hand_animations` off they open as a screen. The elder's slate stays chalk.
- **Holidays are datapack files** (`data/<namespace>/fairtrade/holidays/<name>.json`): name, days, discount, greeting
  lines, fireworks and their colors, gifts, the fair, the garland, wares for wandering traders. A new holiday needs no
  code.
- Settings under `holidays`: on or off, a holiday every day (to try it out), the noon bell and fireworks, the news on
  joining, gifts, the fair. Operators: `/fairtrade debug holiday` (`date 12-24`, `clear`, `noon`, `gift_reset` so everyone gets
  a gift again, and `lineup`: a row of villagers of every profession and village type and two children, standing
  still, to look over the hats).

### Fixed
- 1.21.1: the flyers on the market board and the calendars hang at a slight tilt, as on 26.x, instead of flat, and
  the garland in the hand curves as smoothly.
- The modules screen (U) ignored clicks on 26.3: modules couldn't be put on or taken off with the mouse.
- A villager could refill everything it sells just by touching its workstation, skipping the work of making it
  again. Now only the day's first restock (the morning one) refills all; after it a workstation refills only what the
  villager buys, and made goods come back when it makes them. Setting `crafting.workstation_restocks_goods` brings the
  old way back.
- "Come in and warm up" and other frosty New Year greetings came from desert and jungle villagers too. They are
  snowy and taiga villagers' own now (`snowy_greetings` in the holiday's file); the rest say other holiday words.
- The bell's locked notice was cut off when long (top respect but not enough trust, for one): now it wraps, and when
  it still doesn't fit, the mouse over it shows all of it.
- A world wouldn't open ("Invalid player data") with Soulbound's possession addon and the radio mod beside Bellringer:
  Bellringer asked a villager for its brain before it had one, and the addon crashed on the empty answer. Found by
  Autismtic.
- With Amendments a cracked bell forgot its crack when the world was saved, and the client didn't hear of it.

## 0.5.1: villagers greet you, masters repair, and you choose how they speak

For Minecraft **26.2**, **26.3** and **1.21.1**, on Fabric and NeoForge. Worlds from 0.5.0 and older load as they are.

### New
- **Greetings.** A villager that sees you come near meets you without words, by what its village thinks of you: one
  of its own gets a bow, a regular or this villager's friend a nod, an outcast a head shake and a turned back.
  Strangers and acquaintances are met as before. The sparkles are yours alone, once a game day per villager. Settings
  under `greetings`: on or off, distance, how often, and from which step villagers bow and nod.
- **Repair at masters.** An armorer, a toolsmith or a weaponsmith of level 4 or more repairs worn items of its trade
  (armor and shields; tools and shears; swords and axes). Sneak and use it with the item: it names the price and the
  time on a form to sign, as a special order's; signed, the item and the emeralds go to it and you get a ticket
  (without the mod on the client, sneak and use it again instead). The price goes by wear and material (a worn-out
  item: 3 emeralds for wood, leather, stone or gold, 6 for iron or chainmail, 12 for diamond), the friend's discount
  counts. It takes at most 6 working hours and the master works on it only at its shop. The ticket brings the item back
  with its enchantments and name: you sign for it on the form, and the ticket stays with you stamped COLLECTED. Brought
  early, the form has a Call off button (sneaking with the ticket does the same) that gives everything back; the ticket
  is stamped CALLED OFF. Use the ticket in the air to read its form. Netherite is refused.
  A master that dies drops the item and the emeralds. Which items each trade repairs is in the item tags
  `fairtrade:repair/<profession>`; settings under `repair`.
- **What a step gives.** Each player's own step with the village now opens more: a Regular pays 10% less for special
  orders; One of us gets them a quarter faster, and the village's iron golem comes from up to 32 blocks for a monster
  that attacks them in the village; the Keeper, when a trade opens, hears in chat where in the village the same is
  sold cheaper (who, where, both prices). Steps and amounts under `perks`.
- **Each player chooses how villagers speak to them.** The first time you join a world after installing or updating,
  a window shows both ways side by side, with a villager drawn in each: in words (lines in bubbles over their heads)
  or without words (sounds, gestures and a short line over the hotbar). Change it later in the mod's settings ("How
  villagers speak to me"). On a server everyone chooses for themselves; the server's way stays for players without
  the mod, and a server can keep its own way for everyone (`messages.players_choose_voice`).
- **Villagers say more in words.** Greetings come with a line ("Hello, neighbour!" to one of their own, a cold word
  to an outcast), a master taking, refusing and handing back a repair says so in its own words, and the keeper's tip
  is whispered. Without words it all stays as before.

## 0.5.0: village trust, an elder, and a bell you have to earn

For Minecraft **26.2**, **26.3** and **1.21.1**, on Fabric and NeoForge. Worlds from 0.4.x and 0.3 load as they are:
villagers start with no bonds, the owners of bells keep them and start trusted, and old customers of a village start as
acquaintances.

### New
- **Villager affinity.** Every villager has its own attitude to every player. It grows from trades with that villager
  (+1), tip emeralds (+1.5) and special orders collected (+8), up to 6 a day from trades and tips and 100 in all, and
  half as fast away from its own shop. A villager kept locked up or in a boat, tired, overworked, on strike or hired
  away warms to nobody. A villager that dies takes its friendships with it. Settings under `affinity`.
- **A friend's price.** A villager sells a little cheaper to a player it knows: up to 6% at the closest bond, less
  in proportion below it. The price is yours alone, the trading screen names it ("Bond: -2.4%"), and the price floor
  still holds. A villager kept locked up or in a boat, overworked, on strike or hired away gives no such discount.
- **Bonds cool.** After 5 game days without a trade, a tip or an order a bond loses a point a day, but never all of
  it: a close friend stays a friend, a friend stays friendly, a friendly villager keeps half. Only one that just knew
  your face forgets you.
- **Jade** shows how the villager you look at treats you and what that takes off its prices ("Bond with you: a
  friend, prices -3%"), only to you; the points too in creative mode. It has its own switch in Jade's plugin settings.
- **Village trust.** A village has one opinion of each player, and a name for it: Stranger, Acquaintance, Regular,
  One of us, Keeper of the bell (and Outcast at the other end). It comes mostly from how many of its people are your
  friends: the mean of your best bonds, over as many villagers as the village has (no fewer than 3, no more than 8),
  so one caged villager is not a village's trust. Deeds for the village add to it, what the village holds against
  you takes from it. A step is told with a nod and a line over the hotbar when you gain or lose it. In a world from
  an older version, trades already made with a village give its old customers a start. Breaking the bell wipes
  nothing: the villagers take the village's trust to their next bell, as they do the union. For now the step is
  shown only; what it opens comes next. Settings under `trust`.
- **Jade on a bell** shows your standing with that village and a bar to the next step, only to you; the union tablet
  shows it as the first line of "My affairs".
- **"Villages" on the union tablet.** A third page: every village that knows you, how far off it is, your step there
  and a bar to the next one (the numbers too in creative mode). The village you are in comes first, then the nearest;
  without the mod on the client the same comes as chat lines.
- **The village elder.** The most experienced working villager of each bell is its elder: sparkles over its head now
  and then, "Elder of the village" in Jade. Killed, hired away or long gone, the next one takes over, and the players
  about the bell are told. Sneak and right-click the elder with an empty hand: its chalk slate shows what the village
  lacks today and what is dearer for being bought a lot, who keeps its laws, and on the second page your step there,
  your friends, your deeds and what is held against you. The same slate opens from the **Elder** button on the laws
  screen of the bell. Settings under `elder`.
- **A village's bell has to be earned.** A free bell villagers meet at goes only to a player who is One of us to the
  village with trust 60 or more, and its elder has to be by the bell, awake, to hand it over: it nods, the bell rings,
  and the players about are told who keeps the laws now. The laws screen says what is missing ("you are Regular, it
  takes One of us"). In single player an Acquaintance is enough and no elder is needed (`ownership.solo`: Off, Easy,
  Full). Cheats in a single player world don't skip this; operators of a server or a world opened to LAN still pass.
  A bell with no villagers about (none meeting at it, none grown within 32 blocks) is the founder's at once, as
  before; a new bell put up in a village is not. If the elder is away, **Call elder** on the laws screen brings it: it
  glows and leaves sparkles on its way, walks to the bell and hands the village over, the laws as they stood. The bell
  rings three times and the elder, in a few words over the hotbar (a speech bubble with `speech_style` Normal), tells you
  the bell is yours; it stays by the bell facing you for a few seconds (`ownership.ceremony_seconds`) before it goes.
- **Bells already owned stay with their owners**, and their villages start out knowing them: the owner as One of us,
  the council members as Regulars. That regard fades while the player stays away, as deeds do.
- **A kept bell doesn't give way.** Another player's bell, and the block it hangs on, can be hit for ever without
  cracking, instead of breaking and coming back; its owner, its council and operators break it. So does a bell with a
  rally going on, for all but operators. A free bell anybody may break, and it still remembers its village.
- `/fairtrade rally <bell>` and `/fairtrade laws release|clear <bell>` find the bell within 2 blocks of the position
  given, so `~ ~ ~` works standing on or beside it.
- The attitude chart on the union tablet runs level up to the first entry of the journal, instead of sloping from the
  left edge across days when nothing happened.
- **Gifts to the elder.** Sneak and use the elder with a good the village needs today in hand: it takes one parcel (as
  much as a villager takes in one trade) into the village's warehouse, and the village counts it as a deed for it. Up to
  3 parcels a day, up to the most deeds a village counts; with deeds a village can name you Keeper of the bell. The
  elder's slate shows the parcel sizes and how many it still takes. Settings under `gifts`.
- **Witnesses.** A villager's home wrecked counts only if a villager of the village saw it; a killing counts in full
  only then, half if nobody saw (the village finds the body and suspects). The witness turns to you, gasps and thinks
  less of you, and you are told who saw. Settings under `witness`.
- **Outcasts and the way back.** A player whose trust with a village falls to the bottom is its outcast: its
  villagers turn away, won't trade or take tips, and warm to him no more. The elder's slate lists a penance, goods the
  village lacks (or emeralds); sneak and right-click the elder with them in hand. Done, the village takes you back,
  forgives what it held against you, but with a scar: for 20 days its villagers sell to you at half again the price,
  without discounts, bonds grow slower and the step stays at Regular at most. Falling again during the scar doubles
  the next penance. Settings under `outcast`.
- **Ten new advancements:** a friend and a close friend among villagers, each step of a village's trust, One of us in
  two villages, the bell handed over by the elder, and (hidden) being cast out and taken back.
- `/fairtrade debug affinity`, `affinity set <points>` and `affinity idle <days>` for testing; `/fairtrade debug
  trust`, `trust deeds <amount>` and `trust grant <step>` (the village at once thinks of you as that step).

### Fixed
- **Rallying villagers walk to the rally.** One that earlier found no way somewhere (to its shop or bed) could stay
  where it stood with its placard for the whole rally.
- The Russian line of the union tablet on how far a rally is reads correctly with any numbers.

## 0.4.3: days that never get stuck, small fixes

For Minecraft **26.2**, **26.3** and **1.21.1**, on Fabric and NeoForge. Worlds from 0.4.2 and older load as they are.

### Fixed
- **Days no longer get stuck.** The village's day count (grievances, rallies, petitions, orders' days) followed the
  world clock, so on a server whose clock stands still or was set back the days stopped, and a rally or a grievance
  could last for ever. The mod now counts days on its own: when the world clock stands still, a day passes after
  `calendar.stuck_day_minutes` real minutes (20); when it is set back, the count simply goes on.
- **A payoff never costs more than one stack.** With a high payoff setting, a broken promise or many earlier payoffs
  the price could pass 64 emeralds, which can't be held in a hand: the rally could not be paid off. It is capped at 64.
- **A hired villager no longer waits for good.** If the employer stays away (offline or in another world) for
  `contract.absent_days` days (14), the contract lapses and the villager may take a job again.
- **No rally in an empty village.** A rally now waits until a villager of the village is about, instead of starting
  with nobody and ending as ignored.

## 0.4.2: safer servers, a union that remembers, orders that can be cancelled

For Minecraft **26.2**, **26.3** and **1.21.1**, on Fabric and NeoForge. Worlds from 0.4.1 and 0.4.0 load as they are: the union's data moves over by itself.

### New
- **Cancel a stalled special order.** When the work on an order has stood still for `orders.cancel_after_days` days
  (2), bring the ticket to the master: the order is cancelled, the deposit comes back and the ticket is stamped
  CANCELLED. Before that the master says how many days are left; an order going on can't be cancelled.

### Fixed
- **Empty chests in rich-village houses.** The chests and barrels of the houses the mod adds to rich villages were
  always empty: they were saved without a loot table. Now each one fills itself like a vanilla village chest of its
  trade (armorer, butcher, cartographer, cleric, fisherman, fletcher, leatherworker, mason, shepherd, toolsmith,
  weaponsmith; the house chest of the biome for farmers and librarians). Furnaces, smokers and blast furnaces cannot
  take random loot in Minecraft, so they hold a little coal or charcoal, and smokers and farmers' furnaces some
  cooked food. Only villages generated after the update get it; houses already in a world stay as they are.
- **Breaking the bell no longer ends a rally or wipes the village.** While a rally is on, its bell can't be broken by
  players (operators aside) or explosions. A broken bell now drops as a bell that remembers its village's laws, owner
  and council: put it down elsewhere and the laws go on there (`laws.bell_remembers_village`).
- **The village's old bell is cracked.** Any village's bell taken down (laws, a union or villagers of its own) drops
  cracked: the icon shows cracks, it no longer stacks with plain bells, and put up again the bell itself shows cracks.
  A crafted bell stays whole.
- **The union lives in the world, not in the bell block,** and follows the villagers: break the bell and put up any
  bell, a crafted one too, and what the village held against players is still there; its villagers bring it to their
  next bell (the larger of each grievance when two meet, never twice). Old worlds move over by themselves. A rally
  going on or planned goes along too: breaking the bell mid-rally no longer starts it over with a new petition.
- **Villagers lost their bell when it was moved.** A villager remembered the old spot until it walked right up to it,
  so the mod saw nobody round a new or moved bell. Now a villager whose bell is gone takes the nearest bell within
  `laws.bell_search_radius` (48 blocks) within a few seconds. A villager whose bell still stands keeps it: a second
  bell nearby doesn't lure a village away.
- **Jailbreak no longer breaks blocks by default.** New setting `rallies.jailbreak_mode`: `ESCAPE` (default), the
  prisoner slips out and turns up at the bell, leaving a note in the cell; `BREAK`, the old way, now only breaks blocks
  tagged `fairtrade:cage_breakable` and asks protection mods first (NeoForge grief event, the mobGriefing game rule).
- **Server holes closed:**
  - "Build it now" checks every block: spawn protection, the world border, unbreakable blocks and the block a bell
    hangs on are left alone, and the player hears how many. It is for operators by default now
    (`blueprints.build_now`); alone in your own world you count as one.
  - A contract can't hire away a villager working in someone else's shop or village.
  - An owned bell protects only the block it hangs on, not every block next to it: a bell put against someone's wall
    no longer makes the wall unbreakable. Taking a free bell needs the right to build there.
  - A bell can't be given a schedule without work hours.
  - Shared blueprint ghosts send whole blueprints once a second at most, however the client switches who sees them.
  - Ledger clicks, the tablet, the calendar and "building done" wait a moment between uses; the ledger reads the
    recent look at a shop instead of looking it over again each click.
  - On Fabric the mod's right-click handlers run after protection mods, and acting on villagers respects spawn
    protection.
- **Union fixes:**
  - Rallies ignored are forgotten once nothing is held against the player: the golem no longer comes for ever, and the
    village can thank somebody again.
  - Putting things right after a rally earns a small kind word (`rallies.met_gossip`), once a week at most
    (`rallies.met_gossip_days`), instead of the biggest discount from every rallier each time.
  - Hits are their own reason: they bring no rally (nothing to put right), the village just won't trade with whoever
    hits its villagers while the points last. Ten slaps no longer shut the whole village's trade. Old saves are read
    the new way.
  - A locked-up child is held against whoever shut it in: the player who put a block close to it
    (`rallies.child_trace_radius`, within `child_trace_days`) or who put down the boat or minecart it sits in. A
    player merely standing near is no longer blamed.
  - A culprit who stays offline through their whole rally has it counted as ignored.
  - Tips no longer buy off a killing. The payoff grows with the grievance (`rallies.payoff_per_points`) and with each
    payoff (`payoff_growth`, remembered `payoff_memory_days`).
  - With the day's clock stopped a rally ends after `rallies.rally_max_minutes`; the once-a-day limits (hits, trades
    with prisoners, homes wrecked) survive a restart; only the best 32 traders are counted for thanks; the golem's
    retry is per village.
- **Special orders and work:**
  - A master whose order can't go on (away from its shop, a key station gone) trades as on a break, and now the trade
    stays open, with all its offers, instead of closing a second later.
  - Making a sold-out offer again raises its demand as a vanilla restock does: prices of well-sold goods go up again.
  - An idle round (a villager going round its stations with nothing to make) no longer keeps the stations from
    players or other villagers, and lights no ovens. An oven a villager lit for its work goes out if the game stopped
    while it worked there.
  - A day without sleep hours has no breaks: its free night between two shifts no longer counts as a lunch.
  - A workstation of the shop's own kind is no decoration: a second barrel by a fisherman's shop is free for the next
    fisherman.
  - A Hero of the Village no longer gets the hero discount twice on an order's offer row (players without the mod).
  - `orders.work_days`, `keep_days` and `price` are kept within sensible bounds.
  - A villager that loses its job from exhaustion frees the workstation the ledger bound it to.
  - Market and day-off mornings are announced again after the time is set back, and the market's wandering trader
    keeps to the `spawnWanderingTraders` game rule.
  - Fence gates a villager opened no longer stay open for a hostile mob standing in them.
  - Market boards side by side share what they found about each trader, instead of each looking every trader over.

## 0.4.1: the hourly day, tips, demand and a quieter village

The mod is called **Bellringer** now. For Minecraft **26.2**, **26.3** and **1.21.1**, on Fabric and NeoForge. Worlds from 0.4.0 and 0.3 load as they are: saved schedules are read as before.

### Added
- **Lunch breaks.** A free hour between working hours is a break: the villager rests (fatigue goes down as in the
  evening without a bed) and goes to a campfire near its workstation, or to the bell, to eat bread (`laws.lunch`).
- **Schedule templates** on the laws screen: vanilla day, with lunch, two shifts, night shift, and the village's day
  for a villager. The hour now is outlined, and an hour under the mouse says what it is.
- The market board and the Ledger show what is in demand in the village: how much dearer and for how many days.
- A trade tells you when the villager remembers your tips (its discount today), and the villager report and Jade say
  when it is on a break. A lucky tip shows hearts.
- **Search the settings by letters.** The settings screen has a search box: a few letters in order are enough ("уст"
  finds "Усталость", "wrk rt" the work rate). The market board search finds by letters too.
- **Copy a day.** On the laws screen Ctrl+C copies the day and Ctrl+V pastes it on another bell or villager.
- **Lunch on the shop sign:** in a break the sign shows bread.
- Three new advancements: A Generous Hand, Lunch Break, In Demand.
- The Ledger's guide has chapters on the hourly day, tips and demand, and how villagers talk.
- **Schedules painted by the hour.** The laws screen shows the day as 24 cells: click an hour to change it (work, free
  time, sleep, meeting), hold and drag to paint more, or pick a brush. A lunch break or two shifts are possible now;
  the meeting at the bell is set by hand. Schedules saved before load as they were.
- **Village demand.** Buying a lot of one item in a village makes it dearer at all its traders: 8 purchases a day are
  free, then +2% each, at most +20%, gone 3 days after the buying stops. Settings under `demand`.
- **Villagers speak no language** by default (`messages.speech_style`: IMMERSIVE). They murmur, rallies chant in a drum
  rhythm, and what you need to know comes as a neutral line over the hotbar. NORMAL brings their lines and bubbles back.
- **Tips.** Shift + right-click a villager with an emerald: it takes up to 4 a day from you, every 2 emeralds soften one
  point of what its village holds against you, and the first tip of a day has a 35% chance to win a 4% discount from
  that villager the next day (the price floor still holds). Settings under `tips`.
- **Showcase keeper.** Right-click a showcase: its shopkeeper glows and a line over the hotbar shows its name, tier and
  whether it is open.
- Shop signs show pictograms (emerald, crossed emerald, emerald with an arrow, moon with zzz) instead of words.

### Changed
- The mod is called **Bellringer** inside the game now (it was Villager Union). Mod id, commands and saves are the same;
  the jars are named `bellringer-...`.
- The Fabric 1.21.1 jar accepts exactly Minecraft 1.21.1 (it also loaded on 1.21.2 to 1.21.11, where it crashes).
- Creative tab: each showcase shows its trade's look (26.x).
- Ordinary village houses no longer grant the shop tier by themselves: a basic workplace is a stall, with x1.0
  villager trade experience instead of x1.25. Villagers in ordinary villages level a little slower; improving the
  workplace still earns higher tiers by the usual rules. Tier-marked rich village houses keep their tiers.

### Fixed
- A master with a special order it could not work on (its shop broken, a key station gone) turned every player away
  in working hours for good. Now it trades as on a break until it can work on the order again.
- Tipping a villager on the day of its tip discount could move the discount to the next day: today's stays now.
- The Ledger and the villager report showed the working day as "from, to", wrong for a day with a break: they list
  the working hours now ("8-12, 13-17, 8 h").

## 0.4.0: the village calendar, shops that compete, showcases and rich villages

For Minecraft **26.2**, **26.3** and **1.21.1**, on Fabric and NeoForge. Worlds from 0.3 load as they are: bells whose
laws were set before keep living without the calendar until their owner turns it on.

### Fixed
- Shop signs reach their workstation 5 blocks away (it was 3, too short for a sign over the door; setting
  shops.sign_radius).
- 1.21.1: the advancements "Special order", "Kept word" and "Broken promise" did not load (their icon named a model
  component that 1.21.1 lacks), and "Masterpiece" under "Special order" went with them. They show a plain paper icon there.
- 1.21.1: the "Villager Union" tab of the advancements screen had a purple and black checkerboard for a background (the
  texture's path is written differently there).
- NeoForge 1.21.1: another mod's machine acting as a player (Create's deployer, a ComputerCraft turtle) that used a
  villager crashed the server; the mod now sends nothing to such fake players, on every version and loader.
- The mod list in the game (Mod Menu, NeoForge's mods screen) credits `_gerostray_` for the rich villages' houses too.

### Changed
- **Honest shop tier: a village house gives no discount by itself.** A house the village was built with still makes
  its villager's workplace a shop (the experience is a shop's, x1.25), but the prices only get the discount of the
  tier built for it by the rules. A plain village house now trades at a stall's price, about 5% dearer than before;
  done up by a player to a shop or a store, it keeps that tier's discount (through the price floor as before). The
  trade badge says "Village house: no discount" and /fairtrade inspect explains it. Setting: "Village houses give the
  shop discount" (pricing), off by default; on brings the old prices back.
- **Rich village houses keep their tier.** A house of a rich village is built as a stall or a shop, and its shop goes
  no higher however it is done up: a store is the player's to build. /fairtrade inspect says so. Setting: "Rich
  village houses keep their tier" (shops), on by default. Data packs get it with a house template whose name ends in
  `_tier1` or `_tier2`.

### New
- **Creative tab.** Everything of the mod on a tab of its own, "Villager Union", with a showcase in each trade's look
  ready to put up (it serves only a shop of that trade). The items stay on the vanilla tabs too.
- **Hints.** Every item and block of the mod says in a grey line under its name what it is for, and the ledger's guide
  has two new chapters: the village calendar, and showcases and rival shops.
- **Getting goods ready.** With nothing to make, a villager at work now and then goes round the stations of its trade
  anyway (about every minute and a half, for 25 seconds) while a player is near: a shop looks busy even before anyone
  buys. Only looks. Settings: crafting.idle_rounds, idle_round_seconds, idle_round_pause_seconds.
- **Market map.** Right-click the market board with an empty map: it becomes a map of the village round the bell with
  an icon on every shop (a book for a librarian, a fish for a fisherman, a sword for a weaponsmith...) and the list of
  shops in its tooltip. Settings: market_board.map, map_scale.
- **Redstone.** A comparator by the market board reads how many shops round it are open (0 to 15: shopkeepers in their
  working day); one by a bell
  reads the time of its village's day: 1 free time, 2 work, 3 gathering, 4 sleep, 5 day off, 6 market hours (by the
  bell's laws and calendar, or vanilla's day without them). Settings: market_board.signal, calendar.bell_signal.
- **Showcase.** A new block (glass panes, an emerald and planks) for the front of a shop. It takes the look of the trade
  of the shop it stands at (a glass case of books for the librarian, ice for the butcher and the fisherman, a crate of
  hay for the farmer, a rack for the smiths, wool for the shepherd...) and shows up to three things the shopkeeper
  sells, so the street can see what a shop has. The goods are only shown: nothing can be taken or dropped. The
  shopkeeper lays them out at the start of its working day, walking to the front of the showcase, and packs them at
  the end (its counter waits meanwhile); at night and on a day off the showcase stands empty, its look stays. A sold
  out offer leaves it; a novice that only buys yet shows what it buys. The shop
  houses (tier 2) of the rich villages have one by the door. A showcase counts as a counter for the shop rules (like
  slabs, stairs and trapdoors). Settings under shops (showcase, reach, goods, update, laying out).
- **Shop competition.** Shops of the same trade at one bell bring each other's prices down: 3% for each rival, 10% at
  most, through the price floor. A rival counts while it is a real shop with its keeper at work there: a villager
  locked up, in a boat, off work or on sick leave is no rival, so a street of shops pays and a cellar of caged
  librarians doesn't. The trade badge says "Rivals: 2", /fairtrade inspect and Jade show the price. Settings under
  shops: competition, rival_discount, max_rival_discount, rival_recount_seconds.
- **Rich villages.** Every village biome (plains, desert, savanna, snowy, taiga) has a rarer rich variant (about a
  quarter as often as the ordinary ones, never right next to one) whose houses are mixed with shops built for the
  mod's rules: each of the 13 trades as a stall and as a shop, in the biome's own style.
  They are real shops, held at the tier they are built as; a store is still the player's to build. Houses built by
  `_gerostray_`, with thanks.
- **The village calendar.** A bell with laws keeps a calendar: a week of seven days named after the trades (the
  seventh is Union Day), months and years. Every third day is a **market day**, every seventh a **day off** (a market
  day wins when they fall together). The owner turns it on or off on the bell's laws screen.
- **Market day.** In their working hours the villagers stand in a ring round the bell and trade there, 5% cheaper (the
  price floor still holds); they make nothing meanwhile. A master on a special order stays at its shop and works on
  it. When the market opens the bell sounds and players nearby read the news; now and then a wandering trader comes.
- **Day off.** The villagers rest instead of working and don't trade at all ("has a day off today"); the day counts as
  rest against fatigue, and a special order waits.
- **Night shift.** A law with working hours between 18:00 and 06:00 costs 10% more, on top of fatigue.
- **Shop signs** say BUY in the market hours and OFF on a day off. The **market board** shows the calendar's news
  (today's or tomorrow's market or day off, or the night shift), the **ledger** today's date and day, **Jade** a
  market day or day off.
- **Wall calendar.** Craft it from paper, a stick and black dye and hang it on a wall: it shows the month, the
  village's market days and days off, and lets the village's players mark days (the marks are kept at the bell, so
  every calendar of the village shows them).
- Settings: a new "Village calendar" section (week, month and year length, how often markets and days off come, the
  market price, the wandering trader's chance, the night shift markup, the market's radius round the bell).
- Operators: "To market day" and "To day off" in the debug panel.
- **Blueprints picked with a stick.** Operators right-click one corner of a building with a stick, then the opposite
  corner: a frame shows the area (green when it fits a blueprint, red when it is too big), and
  `/fairtrade blueprint save <name>` saves it without typing coordinates. `/fairtrade blueprint clear` drops the
  corners. The old command with coordinates still works; for other players a stick stays a stick. Settings: on/off and
  the two frame colours. After a save the corners are cleared, so the next save can't take the same building again by
  mistake. Lime concrete (setting: marker blocks) standing on a picked corner is left out of the blueprint, so the
  marks you click don't end up in the house.

## 0.3.3: fixes for 1.21.1

For Minecraft **26.2**, **26.3** and **1.21.1**, on Fabric and NeoForge. Worlds from 0.3.2 load as they are.

### Fixed
- **1.21.1: the butcher can be a store again.** Its chains now count (they never did on 1.21.1, even in
  `/fairtrade demo`), so a butcher's shop can reach the top tier and the butcher can cut meat at them.
- **1.21.1: the cartographer can be a store again.** Its map stand is the lectern on 1.21.1, in the demo workshop and
  in its blueprint, so the cartographer gets its top tier and its station back.
- **1.21.1: lanterns count for the librarian**, next to candles.
- **1.21.1: whole butcher and cartographer blueprints.** Their chains and shelf no longer turn into air: the
  blueprints have their own 1.21.1 copies, with chains and a lectern.
- **1.21.1: no shelves in the ledger.** Shop lines on 1.21.1 no longer ask for shelves that version doesn't have.
- **Jar names.** The files are named like `villager-union-fabric-0.3.3-mc26.3.jar`: the old "+" in the name got
  lost on download.

### Changed
- The mod's description in the mod list now tells about the union, links to the mod page and its issue tracker, and
  credits martyr_1 for the models of the market board, the shop sign and the placards.

## 0.3.2: Minecraft 1.21.1

For Minecraft **26.2**, **26.3** and now **1.21.1**, on Fabric and NeoForge. Worlds from 0.3.1 load as they are.

### New
- **Minecraft 1.21.1.** The whole mod on 1.21.1, Fabric and NeoForge: shops, laws, special orders, the market, the
  union with its rallies and placards, the ledger and every screen. 1.21.1 has no wooden shelves, so the librarian's
  and the cartographer's shop count bookshelves and lecterns only.

### Fixed
- **Rallies stay rallies.** Villagers at a rally or a thank-you gathering no longer wander off to chat with each
  other: they keep their place in the ring and face the culprit or the bell.
- **Each shop uses its own stations.** A villager at work leaves alone the blocks nearer to another trade's
  workstation than to its own: a fletcher no longer chops sticks from the logs of the shop next door. Smiths of one
  trade still share a forge.

## 0.3.1: fixes

For Minecraft **26.2** and **26.3**, on Fabric and NeoForge. Worlds from 0.3.0 load as they are.

### Fixed
- **Speech bubbles with Essential.** Thin strips no longer show under the villagers' speech bubbles: the bubble now
  draws its own background and tail, so mods that change how text backgrounds look leave it alone.
- **A workstation on the counter.** A brewing stand (or any workstation) standing on a counter of slabs, stairs or
  trapdoors now counts that counter: the shop check looks one block up and down, not only level with the workstation.
- **No more climbing onto the counter.** The villager of such a shop stands on the floor behind the counter, instead
  of jumping up next to its workstation.
- **The workstation counts for its own kind.** An armorer's blast furnace now counts as its furnace, and a
  weaponsmith's grindstone as its grindstone. A leatherworker still needs one more cauldron and a fisherman one more
  barrel besides the workstation, as before.
- **Clearer shop tiers in the ledger.** A profession's page now says what each tier needs: a stall just the basics,
  a shop enough points from any lines, a store more points and everything marked "!".

Thanks to `_gerostray_` for finding the shop bugs.

## 0.3.0: the villagers' union

For Minecraft **26.2** and **26.3**, on Fabric and NeoForge. Worlds from 0.2 load as they are.

### New
- **Rallies.** Villagers remember how you treat them: trading with one kept in a cell or a boat, overworking one
  into sick leave, killing one, **hitting** one (a point a day for each villager) and **wrecking its home**: breaking
  the bed or the workstation it claimed (two points; the rally then demands it gets one again). Push it far enough and the
  next working day the village rallies against you, at the bell or round the prisoner's cell, and nobody there trades
  with anyone. Put things right and the rally ends (the villagers like you better for it), or pay the union off: 16
  emeralds at the bell. Ignore three rallies and the village boycotts you for three days. A rally is only about what
  you did: another player's prisoners don't count against you.
- **Placards.** The villagers hold up what the rally is about: a villager behind bars, children in a cage, a clock with
  too many hours, a gravestone, a slogan, now and then your own face, crossed out. The placard model is by martyr_1.
- **Children** run round the rally with little flags. Locking a child up counts double, and the rally then pickets
  the children's cell.
- **The petition.** Before a rally a villager hands you a sheet with the demands. Sign it with the mouse and you get two
  days to put things right; refuse, and the rally comes. Break a signed promise and the rally comes at once, angrier
  and twice as dear to pay off.
- **A rally of thanks.** When all is well in a village, now and then the villagers gather at the bell for the player
  who trades with them most: a short speech, cheers and a wrapped gift.
- **Breaking out.** Ignore a rally for a prisoner, and next time the picketers break the cell open (wood, glass,
  fences, doors, never stone) or break the boat, and the prisoner walks to the bell. Only with `mobGriefing` on.
- **The iron golem's warning.** During a boycott, or after two ignored rallies, the village's golem walks up to you
  once a day and hits you once: about three hearts, never below four. Not in creative, not on peaceful.
- **A price floor.** Every discount still adds up (curing, reputation, Hero of the Village, a good shop), but no price
  falls below 30% of the base one, or 55% for a villager kept locked up or overworked. Hover over an offer to see how
  its price comes about.
- **Special orders on a signed form.** A villager that becomes a master says so. Its trading screen gets a Special
  order button that opens a paper form: who makes what, the price now and on collection, the days of work and the
  terms. Sign at the bottom to place the order. The ticket keeps the terms and your signature: right-click it to read
  it, with the days left or "Ready, come and collect it!". Hand it to the master and sign "Received": the master holds
  the thing up for everybody to see and hands it over, and the ticket stays with you, stamped DONE. While busy, the
  master trades its simplest goods on its breaks. Players without the mod still get the order as the last trade.
- **The union tablet.** A level 2 cartographer sells it. Right-click it and a chalk board slides up: "My affairs"
  (what the nearest village holds against you this week, the causes, the petition, a boycott) and "Villagers" (who is
  tired, locked up or on sick leave). Words in survival, numbers in creative. **More** grows the board and draws two
  weeks of the village's attitude as a line with every offence, rally and forgiveness on it; hover a point to read
  what happened, and the journal below lists it all by day. Every villager has its trade's sign drawn in chalk by its head: an
  ear of wheat, a fish, a book, a map with a star; the causes and the journal have chalk signs too.
- **Speech bubbles.** What villagers say shows in a bubble over their heads, like a name tag, for about three seconds:
  refusals, the master's news, "sold out, I'll make more", the speech of thanks, the price explained while trading.
  Frequent lines have a few ways of saying them and never repeat twice in a row. Prefer chat? `client.speech`:
  bubbles, chat or both. Players without the mod get the lines in chat or over the hotbar as before.
- **Chants.** A rally shouts its demands in big red shaking bubbles, now and then in chorus, with the villagers' cries
  and angry puffs: "Free the librarian!", "Give the farmer the bed back!", "A promise is a promise!". The rallying
  villagers face you, or the bell (the cell, on a picket) when you are out of sight.
- **Advancements.** A "Villager Union" tab with 21 new advancements: your first stall, shop and store, a labor contract,
  a special order and a masterpiece, the first rally against you and how it ended, a petition kept (or not), a boycott,
  the golem's lesson, a village thanking you three times, a quiet week of trading, and more. Some are hidden.
- The ledger's village page, `/fairtrade inspect`, the market board and Jade show rallies, grievances and boycotts.
- Operators: `/fairtrade rally [<bell>] start|petition|thanks <player>`, `stop`, `forgive <player>`, `debug`, and
  `/fairtrade rally demo` to see a rally next to you.
- **A debug panel for operators:** `/fairtrade debug` opens it (with the mod on the client). It moves the clock on by
  hours or days, to the start of work or to the planned rally, and finishes a special order at once; starts, plans and
  stops rallies; sets grievances, ignored rallies, a boycott or the golem's visit; builds a small test village; and does
  the real thing to the nearest villager (locks it up, puts it in a boat, hits or kills it, works it into sick leave,
  breaks its bed), held against you as in the game. Every button is a `/fairtrade debug ...` command too.

### Changed
- Special orders: a button and a form to sign instead of the master's last trade (for players with the mod). A master
  working on one trades on its breaks instead of not at all, and the order has the same discounts and floor as any
  trade.

### Settings
New in `config/fairtrade.json` and on the settings screen (`/fairtrade config`):
- A new section, **Rallies** (`rallies.*`): `enabled`; the points for each offence (`prisoner_points` 3,
  `killing_points` 5, `overwork_points` 3, `child_points` 6, `birth_points` 1, `hit_points` 1) and the `threshold` 10
  for a rally; `forgive_per_day` 1; `cooldown_days` 3; `payoff` 16; `boycott_after` 3 and `boycott_days` 3;
  `fair_work_hours` 8; `children_join` and `chants`; `petitions` and `petition_days` 2; `thanks`, `thanks_chance` 20,
  `thanks_min_trades` 24, `thanks_cooldown_days` 7, `thanks_gift` 3; `jailbreak` and `jailbreak_after` 1;
  `golem_warning` and `golem_after` 2; `tablet` and `tablet_price` 8; `homes` and `home_points` 2 (a home wrecked).
- `pricing.price_floor` 30% and `pricing.price_floor_mistreated` 55% (0% leaves the prices to vanilla).
- `orders.break_minutes` 1: the master's break after each round of work on an order.
- `rallies.chant_seconds` 6: how often a rally chants (2 at least).
- `client.speech`: what villagers say, in bubbles (the default), in chat, or both.
- The Gentle, Standard and Strict presets now also set the price floor and how strict the union is. They never switch
  anything on or off.

## 0.2.1

### Fixed
- The Fabric jars of 0.2.0 crashed the game at startup (the mod's classes were listed under a wrong package). The
  NeoForge jars were fine; 0.2.1 changes nothing else.

## 0.2.0: first public version

Licensed under MIT.

Renamed to **Villager Union** (the mod id stays `fairtrade`, so worlds keep their data).

Built for Minecraft **26.2** and **26.3**, on Fabric and NeoForge: one jar per game version and loader.

### Added
- The trading screen shows how many more times each offer can be traded before it sells out, under its arrow
  (gold for the last one; `client.show_stock`).
- Village council: the owner of a bell adds friends who may change the laws and schedules too, and can hand the
  bell over or give it up. Nothing of it shows in a single player world.
- Bells can go to the council member seen last when the owner has been away `laws.auto_release_days` days (off by
  default). Operators: `/fairtrade laws release|clear <pos>`.
- Sick leave instead of death: an exhausted villager spends a day in bed and doesn't trade; a cleric with a shop
  nearby makes it pass twice as fast. Death from exhaustion is still there, off by default.
- Owned bells survive explosions and withers (`laws.explosion_proof_owned_bells`), and only the owner, the council
  and operators can break them (`laws.protect_owned_bells`).
- Who may set a villager's own schedule in a village without an owned bell: `laws.schedule_without_owner`
  (default: whoever set it first, and operators).
- Settings screen: `/fairtrade config`, or Configure in Mod Menu (optional).
- Jade tooltip for villagers: state, shop tier, price change, fatigue (optional).
- Tired villagers sigh, exhausted ones sweat, sick ones snore; shop signs click when they open or close. All of it
  can be turned off (`effects.*`).
- `/fairtrade debug perf [seconds]`: how much of the tick the mod takes.
- Switches for what may annoy: trade messages, chat tips, sick leave news (`messages.*`), fatigue separately from the
  laws (`laws.fatigue_enabled`), and the trading badge per player (`client.show_status_badge`).
- Bounds for the final price change (`pricing.min_multiplier`, `pricing.max_multiplier`).
- Settings screen: price changes and chances in percent, Gentle / Standard / Strict presets, Reset all; the most used
  sections come first.
- `/fairtrade inspect` and the ledger show the villager's schedule and fatigue; the market board shows sick leave.
- Shop tiers have names and a store is a real building: **Stall** (a workstation near the bell), **Shop** (roof,
  light, sign, chest, the trade's things), **Store** (walls, floor, windows, a door, a counter, many kinds of blocks,
  and the profession's signature items and every station of its work round, which it can't do without: water to
  quench in for the smiths, a campfire or smoker for a fisherman, an oven for a farmer, logs for a fletcher,
  cobblestone for a mason, a chest for a cartographer or a leatherworker...). They count within 8 blocks of the
  workstation, and for every shop around them: smiths side by side can share one forge. New rule conditions
  `floor`, `variety`, `enclosure`; `required_for` makes a condition a must for a
  tier, `from_tier` counts its points for that tier only, `grants_tier` makes a shop that tier when met. The houses
  and farms a village is built with are shops (`village_house`): 162 of 165 job sites in 25 generated villages.
- `/fairtrade demo` builds a street of workshops: a store for each of the 13 professions with every station of its
  trade, its villager always at work, the bell, the market board, a chest with the mod's items, a villager in a cell
  and one in a boat.
- Villagers stand behind the counter: with a wall behind the workstation, a working villager walks round to the
  free cell beside it with the wall at its back and stays there, instead of roaming around the workstation and
  climbing onto it (`stay_at_shop.behind_counter`).
- Villagers open fence gates: by default only those of their own shop (12 blocks around the workstation), so the gate
  in a counter lets them in and out while pens and farms keep them in; or every gate, or none as in vanilla
  (`shops.villagers_open_gates`, `shops.gate_radius`). The store's door is a wooden or copper door or a fence gate;
  iron doors don't count. Signs are
  looked for 5 blocks around, so a hanging sign over the entrance counts.
- Shops side by side don't share decoration: a bookshelf, a chest or a sign counts for the nearest shop only
  (halfway between, for both). Walls, windows and a door may serve two shops; a neighbour's workstation is no wall.
- Sending villagers with the ledger: Shift+right-click a workstation, then a villager. A jobless villager takes the
  job; one that already traded moves to a new workstation of its profession and keeps its offers. No other villager
  takes a workstation bound this way.
- Workstations that decorate a working villager's shop (a barrel as a librarian's storage) aren't taken by jobless
  villagers (`shops.protect_decor`).
- Shop owners: whoever placed a workstation may send villagers to it; the bell's owner and council manage all shops
  in their village unless `shops.village_owner_overrides_shops` is off. The ledger shows the owner.
- Leisure: villagers need to go out in their free time (to the bell, or 16 blocks from their shop and bed). A day or
  two indoors and a villager is bored (+10%), from the third day gloomy (+25%, restocks once a day, rests worse under
  a law). Shown on the trading badge, in the ledger and in Jade; angry particles over gloomy villagers. With and
  without laws; `leisure.*`, off with `leisure.enabled`.
- Village market: what players sell to villagers (sticks, wheat, paper...) goes to a warehouse at their village's
  bell, and the village uses a trade's worth of each good a day per three villagers. Stock for less than a day: the
  villagers ask a fifth fewer items; for three to five days: more, up to twice as many; for five: they buy none
  ("the warehouse is full: enough for 5 days"), until the village has used some. Prices follow each sale, in the
  middle of a trade too. Each day the village needs the one or two goods that run out first and pays 10% better for
  them; the market board shows the needs and the whole warehouse. No bell, no market. `market.*`, off with
  `market.enabled`.
- Mod icon.
- New ledger texture: a blue merchant's book with gold corners and an emerald, drawn to sit with the vanilla books.
- Villagers make what sells out: buy all of a villager's swords and it tells you to come back in a few minutes, it
  will forge more (write, catch, brew... each profession its own way). It makes them at its shop in its work hours,
  in 3 minutes in a store, 4 in a shop, 5 at a stall, each offer twice a day at most. Meanwhile vanilla's restocks
  don't bring back what it is making; they still refill its other offers. After the second time in a day, and for a
  villager without a shop, it is vanilla's restocks again. What villagers buy goes through the village market. `crafting.*`.
- Villagers at work: while making something, a villager goes round the stations of its trade with the work in hand
  and the sounds and particles of it (a weaponsmith: an ingot heated at the lava, hammer blows on the anvil with its
  arms going, again, a moment of steam in the water, the sword at the grindstone). One round takes the whole making
  time, each step about as long as the real work, and the villager holds up what it made at the end. The round
  follows what it makes: a diamond is cut and set, not heated, gold isn't quenched, chainmail starts as nuggets, a
  stone axe as cobblestone, cooked chicken as a chicken, a lantern is put together from the chest. Every
  profession has its round, with stations up to 10 blocks from the workstation; missing stations, or ones it can't
  get to, are skipped. The station it works at is its own meanwhile: players can't use it
  (`crafting.lock_stations`); a furnace, smoker, campfire or candles burn while it works there. Going round its
  stations, a villager is at its shop. Only while a player is near (`crafting.animations`).
- Stations decide what is made (`crafting.stations_matter`): without a key one, or one the villager can't get to (a
  forge for an iron sword, an oven for bread), it isn't made and the villager says why; without a lesser one it comes
  out worse (tools and armor worn by a quarter for each, marked in red, stacks a third fewer), until a restock or the
  next proper one. The ledger and `/fairtrade inspect` show what a villager can't make in its shop and what comes out
  worse.
- Villagers share stations: a smith that finds the forge in use takes another lava cauldron or waits its turn, so two
  never work at one anvil.
- Special orders: a master (level 5) smith, librarian, cartographer, fletcher or mason in a store offers an order as
  its last trade, half the price for a ticket. It works on it for 3 days of its work hours, selling nothing meanwhile;
  the ticket and the rest of the price get something better than any trade (3 to 5 enchantments on diamond gear,
  books at the highest levels, maps to mansions and monuments, strong arrows, fine stone), good, excellent or a
  masterwork, and what it is shows only then. A tired or gloomy master makes fewer masterworks; a missing station
  makes it a step worse. `orders.*`.
- Villagers don't climb onto workstations, anvils, cauldrons, chests, bells and the like any more: their paths go
  round them.
- Blueprints in the ledger book: buildings for shops with a plan to go through layer by layer and the materials they
  take (with how many of each you carry). They come from the mod, data packs (`data/<namespace>/fairtrade/blueprints`)
  and the server's folder `config/fairtrade/blueprints`: a structure block's `.nbt` or a Litematica `.litematic`,
  older versions updated on loading, an optional `.json` for the name, author, profession and tier. Operators save a
  building with `/fairtrade blueprint save <name> <from> <to>`. The mod comes with a workshop for each of the 13
  professions (tier 3 stores with every station of the trade, the ones of the demo) and a small library.
  `blueprints.enabled`, `blueprints.max_size`.
- Blueprint ghosts: the book shows a blueprint in the world as a see-through ghost that follows the crosshair
  (right-click puts it down, left-click turns it), then counts what is built into it and frames wrong blocks in red.
  Layers as in Litematica: all, only one or up to one (Home), Page Up and Page Down move the layer, a finished layer
  gives way to the next, K jumps to the next layer to build. N and the arrow keys move the ghost along an axis. A
  list in the top right corner shows what the layers shown still need (M slides it away). A finished building's
  ghost goes away (`client.hide_finished_ghost`). J shows the ghost to others: everyone, or the players you pick,
  to build one house together; they see it with your layers and as you move it (`blueprints.share_ghosts`).
- Build it now: in creative mode the book builds a blueprint where its ghost stands, block by block and layer by
  layer in about 5 seconds (`blueprints.build_seconds`, 0 for at once); each player can switch to all at once in the
  book, under Build it now (`client.animated_build`), lighter on a slow computer
  (`blueprints.build_now`: anyone in creative, operators, nobody).
- New models for the market board (a notice board on a post with notes pinned to it) and the shop sign (a chalk
  board on a chain). The shop sign now hangs under a block, like a lantern, and falls when that block goes; it
  shows OPEN or CLOSED on both sides and has no collision.
- The ledger opens as an album on a right-click in the air: a guide with contents, and a page per profession with a
  photo of the villager, its workstation, what its shop needs (points, what only a store counts, what a tier can't
  do without), what a better shop gives and every trade by villager level. Turn pages with the arrows, the mouse
  wheel or the arrow keys; it opens where it was left and shrinks to fit small screens. The village tab: the bell
  (owner, council, working day), the warehouse and today's needs, and the traders nearby with a page each (photo,
  level, shop, state, fatigue, mood, the shop report, current offers). Right-clicking a villager with the ledger
  opens its page (players without the mod still get the report in chat).

### Fixed
- Villagers restocked far more than twice a day: vanilla takes ten minutes since a restock for a new day, so the
  count started again and sold-out goods came back for free besides. Now twice a calendar day, the second half a
  working day after the first, and the free refill once, when the day turns (`crafting.restocks_on_schedule`).
- Villagers got tired without any laws when players slept through the night or the clock was stopped; fatigue now
  follows the in-game clock and only builds up under a law.
- Offers an exhausted villager mixed up could stay sold out after a crash.
- An exhausted villager at its workstation could restock in the middle of a trade and so undo its mixed-up offers;
  it restocks after the trade now.
- A wandering trader's price change could add up after a crash (only with `affect_wandering_trader`).
- `/fairtrade demo` built over whatever was there; now it refuses unless forced, and doesn't duplicate its villagers.
- The market board could be asked to highlight any villager in range.
- Saved data now carries a format version.
- The settings screen changed the settings from the render thread while the server thread was using them.

## 0.1.0: private

Fair prices by villager state, shop tiers from datapack rules, trading badge, Merchant's Ledger, Shop Sign, stay at
the shop, market board, labor contract, advancements, village laws with fatigue, `/fairtrade demo`.
