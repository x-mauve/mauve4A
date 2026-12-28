# Account Switcher design

Approved on 2026-12-28.

## Intent

With two or more accounts, switching means a long press and a menu. A vertical swipe on the avatar in the
navigation bar should do it in one gesture, and show which account comes next.

## When it is on

All of these hold, otherwise the profile tab is the plain one:

- Compact Mode is on and the bottom bar and its Profile tab are shown;
- the Account Switcher setting is on (off by default);
- at least two accounts are in the switcher, and the current account is one of them.

Accounts hidden by a passcode (`PasscodeHelper.isAccountHidden`) are never in the switcher or on its page.

## The tab

- Around the avatar: a gap, then a ring with a linear gradient from the top left to the bottom right:
  light blue `#5BC8E8`, the account's Telegram color, gold `#E0AC3C`. The ends are the same for everyone.
  The account's color is the one its placeholder avatar has.
- To the right: vertical dots, one per account, at most five in view; with more accounts the window scrolls.
  The active dot is a pill in the accent color. As in Material 3, the pill stretches from one dot to the next
  as the position moves. At rest the dots are pale; during a swipe they are at full strength.
- Tap, long press and the horizontal long-press slide keep working.

## The swipe

- Up goes to the next account, down to the previous one, in the order of the long-press menu (login time).
- The position follows the finger, 36dp per account, several accounts per gesture. A haptic tick at each new one.
- Past the ends it rubber-bands, never wraps.
- Ring color, avatar and dots follow the position, on the tab and the card alike.
- The account switches when the finger lifts, because switching rebuilds the whole screen. A cancelled gesture
  springs back and switches nothing.
- After the switch the same tab is open. If the other account has no such tab, Chats.

## The card

- Appears above the avatar on a swipe in either direction: a capsule with the avatar, name, @username, a thin
  divider and the same dots. Without a username only the name; never the phone number.
- A small blue dot on the avatar means the account has unread messages.
- It lives in a layer above the fragments, since a view of the main screen would vanish with the switch.
  It fades out shortly after the finger lifts.
- The white circle in the reference video is the finger. It is not part of the design.

## Settings

Preferences → App Navigation → Account Switcher, right under Compact Mode, opens a page with a switch and a
checkbox per account. All accounts are checked by default, new ones too, so the setting keeps the unchecked ones,
by user ID. Fewer than two can't be left checked. The row is grayed out without Compact Mode and absent with one
visible account.

## Approaches

- **Chosen:** the tab draws the ring and dots itself, the card is a layer in the activity.
- Card inside the main screen: simpler, but it is cut off when the switch rebuilds the screen.
- Switching while the finger moves: rebuilds the screen on every step, drops the gesture and stutters.
