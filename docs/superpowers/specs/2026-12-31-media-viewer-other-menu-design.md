# Media viewer menu: the Other panel

## Intent

The media viewer's three-dot menu can show 13 rows and more. By default it should
show only the everyday actions; the rest stays one tap away under **Other**.

## Design

- Main list: Save to Gallery, the actions picked in settings, then **Other ›**.
- Picked by default: Show in Chat, Reply, Forward, Share, Delete.
- **Other** opens a side panel inside the same popup, with a Back row on top.
- Preferences → Menus and Buttons → Media Viewer Menu lists every action.
  Checked means main list, unchecked means Other. Nothing is removed.
- The six existing keys are kept, so a choice the user already saved still holds.
- If Other would hold a single action, that action stays in the main list.
  With nothing to hold, there is no Other row.
- Save to Gallery (has its own panel) and Stop Download are always in the main list.
- Actions that only apply to some media keep their current visibility rules.
- Stories menu: same look. Copy Photo and Copy Frame are always there.

## Approaches

- Side panel in the same popup (picked): the menu stays short, and the popup
  already does this for download quality.
- Expanding the list downwards: the menu gets long again and needs scrolling.

## Non-goals

Other menus (chat, message, video speed) do not change.
