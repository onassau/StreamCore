# Add people with a tap

*Planned for [v0.9.7](roadmap.md#planned-the-order-until-v10), by owner decision of 1 January 2027. Not built.* [Documentation home](../README.md)

![Drawn proposal: hold the phones together, choose what Sanne gets, she joins, and she can watch](../images/add-people-plan.webp)

*A drawn proposal in Dutch with an invented provider, people and films, not the app.*

Hold two phones together. You choose what the other one gets, the other person selects **Join**, and can watch without setting anything up. What exists today is [pairing by touch or by code](https://github.com/onassau/StreamCore-SyncedDevicesMesh/blob/develop/docs/features/pairing.md), on the pairing page of Mesh only.

## The steps

1. Hold the devices together while StreamCore or Mesh is open on both, or scan the code on the other screen. Nothing is shared yet.
2. Choose whose device it is: an existing profile, somebody new, or yourself.
3. Choose what goes along, see the whole list, and confirm with your fingerprint or screen lock.
4. The other person sees the same list and selects **Join**.

StreamCore answers a touch on its ordinary screens, except while something plays. Mesh has to be installed on both.

## What you choose

| Part | Somebody else's device | Your own device |
| --- | --- | --- |
| Provider, per account | The account you do not use first | All accounts |
| Profiles | Only that person's | All |
| Settings: language, subtitles, view | On | On |
| Film information from your devices | On | On |
| Looking up films itself | Off; needs the Companion with its own key | Off |
| Heavy work only while charging | On | On |
| Go on watching on other devices | On | On |
| Introduce it to your other devices | On | On |

- All profiles on a shared tablet also shows everybody's viewing history there. The choice says so.
- Each account shows how many people can watch at once. With your only account, a notice says beforehand that you may have to take turns.
- A new password at the provider goes by itself to everybody who got that account from you.
- Everything can be changed later under **People and devices**, without another touch.
- The catalog does not travel. The new device fetches it from the provider.

## How the account travels

1. **The touch** exchanges public keys only, as today. No password goes over NFC.
2. **The envelope** is sealed for StreamCore on that one device and travels over the encrypted connection of Mesh, on the same Wi-Fi. Mesh carries it and cannot read it.
3. **It opens once,** after **Join**, and expires after ten minutes. Then it is deleted.

The new device does not show the password, and cannot add others unless you allow it. Removing somebody deletes the account there at the next contact. That is no guarantee: only a new password at the provider really shuts somebody out.

## Rules this changes

These hold until this is built; then the pages and rules of Mesh change with it.

| Now | Then |
| --- | --- |
| A password never travels between devices | Only when you choose and confirm it, per account and per device |
| Every device is paired with each other one by hand | Your device may introduce the new one to the rest of your group |
| Automatic sharing sends only which film it is | Description and poster go along for a device that does not look things up itself |

The key for film information stays on your device.

## Order of building

1. Touch or scan, choose, and hand over the provider.
2. Profiles and automatic work.
3. Introducing the new device to the group.
4. Touch on the ordinary screens of StreamCore.

## To find out first

- Pairing by touch has not been confirmed on two physical phones.
- Since August 2026 some Android phones have their own [Tap to Share](https://blog.google/products-and-platforms/platforms/android/tap-to-share-android/) with the same gesture. Whether it gets in the way has to be seen on such phones.
- A device without a screen, such as a server, would need a code of its own. That belongs to its own design.
