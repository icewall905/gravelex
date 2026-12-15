GravelEx 0.8.1 hardens how the app accepts app and firmware files.

- Refuses unsafe app files when installing: an archive whose contents are listed with too many entries, over-long names, or too many folders; a binary that names a different app than its metadata does; phone-side code over 8 MiB; and app metadata over 1 MiB.
- Applies the same checks when the watch asks the phone for an app file, answering that no data is available rather than sending a file that fails them, and aborts the transfer cleanly when a file fails to read partway through.
- Checks a firmware archive's structure and caps its manifests before an update is installed.
- Follows the PebbleOS changelog's paging and allows its spaced version numbers, so firmware update checks keep working.
