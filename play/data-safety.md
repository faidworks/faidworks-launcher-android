# Data safety form

- **Does your app collect or share any of the required user data types?** No

Google requires the form and a privacy policy even from apps that collect nothing.

## Why the answer is no

Google defines collecting as transmitting data from the app off the device. Data that is only processed on the device does not count.

- The app has no internet permission, and no ads, analytics or crash reporting libraries.
- Installed apps, searches and notifications are only used on the device.
- Backup files are only saved when the user asks, where the user chooses.
- Android's own device backup may include the app's settings and layout, if the user has it turned on. The app does not send this itself, and Faidworks cannot access it. The privacy policy mentions it.

Check this again before adding the internet permission or a library that sends data.

[Google's definitions](https://support.google.com/googleplay/android-developer/answer/10787469)
