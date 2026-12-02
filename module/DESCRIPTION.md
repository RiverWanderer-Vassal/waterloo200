# Waterloo 200

For players: Waterloo 200 (Vento Nuovo Games) is a block game of the battle of 18 June 1815 over 115 Areas, for two
or three players or solitaire. This module plays it with fog of war and knows the second-edition rules: random
deployment, Impulses and turns, movement and Line of Communication checks, a Battle calculator that applies the
losses, Reorganization and Reinforcements, the Prussian arrivals, Area control, Morale and victory. Rule breaches
are flagged in the chat log, never blocked.

For developers: the module is generated from source (`src/build.py`, `data/areas.json`, `data/units.csv`) and its
rules code (`java/src/waterloo200`) is tested headlessly on Vassal 3.8.0 and 3.8.4 by `./build.sh`.
