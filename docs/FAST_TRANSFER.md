# Fast transfer (Wi-Fi hotspot) · beta

Send songs from one phone to another **without internet, mobile data, Bluetooth or Google Play services**.
The sender's phone creates a **private Wi-Fi hotspot**, and the receiver joins it and downloads the songs
directly from the sender.

```
 Sender phone                                  Receiver phone
 ┌───────────────────────┐   private Wi-Fi     ┌───────────────────────┐
 │ 1. Picks songs         │ ◀────────────────▶  │ 3. Scans the QR code   │
 │ 2. Starts hotspot and  │   (no internet)     │ 4. Joins the Wi-Fi     │
 │    shows a QR code     │                     │ 5. Downloads and checks│
 └───────────────────────┘                     └───────────────────────┘
```

It sits in **Settings → Fast transfer (Wi-Fi hotspot) · beta**, separately from the standard
**Send songs via QR** (Google Nearby), which keeps working as before.

---

## 1. Before you start

| | Sender | Receiver |
|---|---|---|
| Android version | **8.0 or newer** | Any version that can run OfflineBeats |
| Wi-Fi | Not required | **Must be on** (no internet needed) |
| Location | On, for Android 12 and older | On, for Android 12 and older |
| Mobile hotspot (tethering) | **Must be off** | – |
| Permissions | Nearby devices (Android 13+) or Location | The same |
| Screen | Keep the QR screen open | Keep the receive screen open |

The app checks these itself and shows a **Turn on** button for anything that is off. It continues
automatically once everything is ready.

---

## 2. Steps for the sender

1. Open **OfflineBeats → Settings → Send via Wi-Fi hotspot**.
2. Choose the songs (and playlists, if any) → **Continue** → confirm.
   The app packs them into a `.songpack`.
3. Allow the permission if asked, and turn on Location if asked.
4. Wait for **"Starting a private Wi-Fi hotspot…"**. Your normal Wi-Fi may disconnect for a moment.
5. The screen shows:
   - a **QR code** with the app logo,
   - the **Wi-Fi name and password** (only for joining by hand),
   - **Code expires in 9:59**,
   - the pack details and the steps.
6. Let your friend scan it. Keep the screen open until it says **Sent**.
7. When it finishes, the hotspot turns off by itself → **Done**.

## 3. Steps for the receiver

1. Turn **Wi-Fi on**. Being connected to the internet doesn't matter.
2. Open **OfflineBeats → Settings → Scan a QR code** (or **Receive via Wi-Fi hotspot**).
3. Scan the sender's QR code.
4. **"Joining Wi-Fi …"**: when the phone asks, tap **Connect**.
   If it warns that the network has no internet, choose **Stay connected** / **Keep**.
5. **"Connecting to the other phone…"**, then a progress bar with % and MB.
6. The file's size and SHA-256 checksum are checked, then **Songs received**.
7. Tap **Review & import** → pick what to import → done. (**Later** keeps it in the received list
   on Home.)
8. The phone leaves the private Wi-Fi by itself and goes back to its normal network.

---

## 4. Problems and fixes

| Message | What to do |
|---|---|
| *Your mobile hotspot is on* | Sender: turn off the mobile hotspot in quick settings, then **Try again** |
| *Couldn't start a private hotspot* | Sender: turn on Location, turn off the mobile hotspot, then try again. Restarting Wi-Fi can help |
| *Sending this way needs Android 8.0 or newer* | Old sender: use **Send songs via QR**, or share the Songpack by Quick Share or Bluetooth |
| *Couldn't join the sender's Wi-Fi* | Receiver: Wi-Fi on, tap **Connect**, phones close together. Or join by hand with the name and password shown on the sender, then scan again |
| *Joined the Wi-Fi but couldn't reach the other phone* | Sender: keep the QR screen open (don't lock the phone), then try again |
| *The sender didn't accept this code* | The code is old or was replaced: ask for a new QR code |
| *Code expired* | Codes last 10 minutes: tap **Try again** on the sender for a new one |
| *The connection dropped* | Keep both screens on and the phones close, then try again |
| *The file didn't arrive complete* | It was rejected for safety: try again |

**Phone-brand tips**
- **Xiaomi / Redmi / POCO, Oppo, Vivo, Realme:** turn off **Battery saver** during the transfer.
  When asked, allow the app to *change Wi-Fi*.
- **Samsung:** if it says *"Internet may not be available"*, tap **Keep Wi-Fi connection**.

---

## 5. Safety and privacy

- **No internet.** The two phones talk only to each other, over the sender's private Wi-Fi.
  Mobile data is not shared with the receiver.
- **New Wi-Fi password every time**, made by Android.
- **One-time secret key** in the QR code. Without it the sender gives nothing, and after 20 wrong
  attempts it stops.
- **Only the chosen pack** is offered, never other files.
- **Ends by itself** after one successful transfer or 10 minutes.
- **Checked on arrival** (size and SHA-256), and nothing is imported until the receiver reviews it.
- Share only music you own or have the right to share.

**About the permission:** Android requires the `INTERNET` permission for any network connection,
even one between two phones. OfflineBeats declares it **only** for this feature and never contacts
any server. The app has no accounts, ads or analytics.

---

## 6. Test checklist (for this beta)

- [ ] New sender → old receiver
- [ ] Old sender (Android 8+) → new receiver
- [ ] Receiver on Android 10+ (system "Connect" pop-up)
- [ ] Receiver on Android 8 or 9 (switches Wi-Fi by itself)
- [ ] Android 13+ on both sides
- [ ] Mobile hotspot on → shows the "turn it off" message
- [ ] Location off (Android 12 and older) → shows the **Turn on** row
- [ ] Wait 10 minutes → code expired
- [ ] Back out during the transfer → both sides stop cleanly, and normal Wi-Fi returns
- [ ] Large pack (500 MB+) → progress, checksum, import
- [ ] After import, the songs play and show in the Library

When reporting a problem, note: **both phone models, both Android versions, which side showed which
message**, and whether the receiver showed the Connect pop-up.
