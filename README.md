# Essential Key Studio

A small Android app for Nothing Essential Key remapping, with a Nothing-inspired monochrome interface, red status accents, technical monospace labels, and an original dot-matrix mark. It uses no downloaded brand assets or proprietary fonts.

## Features

- Learn the phone's Essential Key and assign single-, double-, triple-press, and hold gestures.
- Toggle the torch, Do Not Disturb, or ring mute; launch the camera, browser, or an installed app.
- Store mappings locally; no network access is requested.
- Accessibility service requests key-event filtering only and disables window-content retrieval.
- Torch requires Camera permission. Do Not Disturb and ring-mute shortcuts require Android's Do Not Disturb access, which the app links to in system settings.

## Run

Open this directory in Android Studio and run the `app` configuration on a Nothing Phone with Android 8.0 or newer. Enable **Essential Key Studio** under Android Accessibility settings, return to the app, choose **Find my Essential Key**, and press the hardware key once. Choose a gesture row to assign its action; torch permission is requested when needed, and DND/mute link to Android's policy-access settings.

The current implementation handles key events while the display is on. Nothing OS may reserve the Essential Key for Essential Space, and device firmware can prevent third-party accessibility services from receiving it. If key learning does not complete on the phone, the OS-level key interception setup is not supported by this first version.
