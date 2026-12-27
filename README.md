# Monster HP percentage
This plugin shows the current percentage or numeric hp of given NPCs.
The plugin remembers the HP when the NPC doesn't have a HP bar shown.

![Image example](https://i.imgur.com/D08OPHy.png)

## NPC Names - Configurations

The plugin allows for special operators/keywords in the NPC names list, making it easier to customize HP displays per NPC.

### ⭐️ Wildcard Matching
To display HP for all NPCs with names that start or end with specific text, use the `*` wildcard at the start or end of the name.

**Example:**  
To display HP text for all monsters that start with example "skeleton", use:  

`skeleton*`

**Note**: An exact name always goes before a wildcard. With `skele*:n,skeleton:p`, "skeleton" shows the percentage and all other matches show numeric health.

### 🔢 Numeric Health Display
To show the numeric health of an NPC (instead of the default percentage), add `:n` keyword after the NPC name. **Note**: Not all NPCs support this option.  

**Example:**  
To display numeric health for "skeleton", use:  

`skeleton:n`

### 💯 Percentage Display
To always show the percentage for an NPC, even when `Numeric All Health` or `Numeric and percentage` is enabled, add the `:p` keyword after the NPC name.

**Example:**  
`skeleton:p`

### 🔢💯 Numeric and Percentage Display
To show both the numeric health and the percentage of an NPC, add the `:np` keyword after the NPC name (`:pn` also works).

**Note**: The examples below have `Append % symbol` enabled in the plugin settings. It's off by default, which shows `450/600 (75)` instead of `450/600 (75%)`.

**Example:**  
`skeleton:np` - Shows for example `450/600 (75%)`

To use this for all tagged NPCs, enable `Numeric and percentage` in the plugin settings. NPCs with their own `:n`, `:p` or `:np` keyword keep that display.

You can change the layout with the `Numeric and percentage Style` setting:

| Style | Example |
|---|---|
| `X/Y (%)` | `450/600 (75%)` |
| `X (%)` | `450 (75%)` |
| `(%) X/Y` | `(75%) 450/600` |
| `(%) X` | `(75%) 450` |

**Note**: NPCs without a known numeric health only show the percentage.

### Or Combine Both!
`skele*:n` - Marks everything starting with skele and sets its display type to `:n` for numeric.

### ❤️ Per NPC Health Threshold Support

Add a number after the name to choose when an NPC switches to the low-HP color:

| Example | Low HP when below |
|---|---|
| `goblin:25` | 25% |
| `skele*:10` | 10% |
| `man:n:10` | 10 HP |
| `boss:np:150` | 150 HP |
| `boss:np:20%` | 20% |

**Note**: The number means HP when numeric health is shown, otherwise percent. Add a `%` sign to always use percent.

### 🖱️ Right-Click Menu

The easiest way to add or change an NPC is to hold `Shift` and right-click it:

- `Monster HP` - Choose `Numeric`, `Percentage`, `Numeric and percentage` or `Default` (uses your plugin settings). `Remove` takes the NPC off the list.
- `Monster HP threshold` - Choose a preset, type your own with `Custom...`, or clear it with `None`.

Your choices are saved in the `NPC Names` list and apply to all NPCs with that name. Changing the display type keeps the threshold, converted between percent and HP if needed.

**Note**: `Remove` is only shown for NPCs with their own entry in the list, not for those shown by a wildcard, an NPC id or `Show All`.

You can turn both menus off with the `Right-click menu` setting.

## 🚀 Example NPC List:

**Notice**: Comma separator

`goblin,man:n,cow:p,zombie:np,skele*,guard*:n,spider:30,dragon:n:10`