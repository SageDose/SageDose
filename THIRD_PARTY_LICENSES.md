# Third-Party Licenses & Font Notices

SageDose itself is licensed under the **GNU General Public License v3.0 or later (`GPL-3.0-or-later`)** (see [`LICENSE`](LICENSE)).

This file documents the third-party open-source fonts and libraries included in SageDose.

---

## Bundled Fonts (SIL Open Font License 1.1)

SageDose bundles the following open-source font files in `app/src/main/res/font/`:

1. **`app/src/main/res/font/fraunces.ttf` (Fraunces)**
   ```text
   Copyright 2018 The Fraunces Project Authors (https://github.com/undercasetype/Fraunces)
   ```
2. **`app/src/main/res/font/plus_jakarta_sans.ttf` (Plus Jakarta Sans)**
   ```text
   Copyright 2020 The Plus Jakarta Sans Project Authors (https://github.com/tokotype/PlusJakartaSans)
   ```

Both Font Software packages are licensed under the SIL Open Font License, Version 1.1. The exact, unmodified license text is reproduced in full below (and is also packaged inside the APK at `app/src/main/assets/OFL-1.1.txt`):

```text
Copyright 2018 The Fraunces Project Authors (https://github.com/undercasetype/Fraunces)
Copyright 2020 The Plus Jakarta Sans Project Authors (https://github.com/tokotype/PlusJakartaSans)

This Font Software is licensed under the SIL Open Font License, Version 1.1.
This license is copied below, and is also available with a FAQ at:
https://openfontlicense.org


-----------------------------------------------------------
SIL OPEN FONT LICENSE Version 1.1 - 26 February 2007
-----------------------------------------------------------

PREAMBLE
The goals of the Open Font License (OFL) are to stimulate worldwide
development of collaborative font projects, to support the font creation
efforts of academic and linguistic communities, and to provide a free and
open framework in which fonts may be shared and improved in partnership
with others.

The OFL allows the licensed fonts to be used, studied, modified and
redistributed freely as long as they are not sold by themselves. The
fonts, including any derivative works, can be bundled, embedded, 
redistributed and/or sold with any software provided that any reserved
names are not used by derivative works. The fonts and derivatives,
however, cannot be released under any other type of license. The
requirement for fonts to remain under this license does not apply
to any document created using the fonts or their derivatives.

DEFINITIONS
"Font Software" refers to the set of files released by the Copyright
Holder(s) under this license and clearly marked as such. This may
include source files, build scripts and documentation.

"Reserved Font Name" refers to any names specified as such after the
copyright statement(s).

"Original Version" refers to the collection of Font Software components as
distributed by the Copyright Holder(s).

"Modified Version" refers to any derivative made by adding to, deleting,
or substituting -- in part or in whole -- any of the components of the
Original Version, by changing formats or by porting the Font Software to a
new environment.

"Author" refers to any designer, engineer, programmer, technical
writer or other person who contributed to the Font Software.

PERMISSION & CONDITIONS
Permission is hereby granted, free of charge, to any person obtaining
a copy of the Font Software, to use, study, copy, merge, embed, modify,
redistribute, and sell modified and unmodified copies of the Font
Software, subject to the following conditions:

1) Neither the Font Software nor any of its individual components,
in Original or Modified Versions, may be sold by itself.

2) Original or Modified Versions of the Font Software may be bundled,
redistributed and/or sold with any software, provided that each copy
contains the above copyright notice and this license. These can be
included either as stand-alone text files, human-readable headers or
in the appropriate machine-readable metadata fields within text or
binary files as long as those fields can be easily viewed by the user.

3) No Modified Version of the Font Software may use the Reserved Font
Name(s) unless explicit written permission is granted by the Copyright
Holder. This restriction only applies to the primary font name as
represented to the users.

4) The name(s) of the Copyright Holder(s) or the Author(s) of the Font
Software shall not be used to endorse or promote products derived from
the Font Software without specific prior written permission.

5) The Font Software, modified or unmodified, in part or in whole,
must be distributed entirely under this license, and must not be
distributed under any other license. The requirement for fonts to
remain under this license does not apply to any document created
using the Font Software.

TERMINATION
This license becomes null and void if any of the above conditions are
not met.

DISCLAIMER
THE FONT SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND,
EXPRESS OR IMPLIED, INCLUDING BUT NOT LIMITED TO ANY WARRANTIES OF
MERCHANTABILITY, FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT
OF COPYRIGHT, PATENT, TRADEMARK, OR OTHER RIGHT. IN NO EVENT SHALL THE
COPYRIGHT HOLDER BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER LIABILITY,
INCLUDING ANY GENERAL, SPECIAL, INCIDENTAL, OR CONSEQUENTIAL DAMAGES,
WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM, OUT
OF OR IN CONNECTION WITH THE USE OR PERFORMANCE OF THE FONT SOFTWARE OR
FROM THE USE OR OTHER DEALINGS IN THE FONT SOFTWARE.
```

---

## Open-Source Runtime Libraries (Apache-2.0)

All runtime code dependencies linked into SageDose are licensed under the **Apache License, Version 2.0**:

- **AndroidX / Jetpack** (Compose UI, Material 3, Material Icons, Activity Compose, Core KTX, DataStore Preferences, Lifecycle, Navigation Compose, Room) — Copyright The Android Open Source Project, licensed under `Apache-2.0`.
- **Kotlin Standard Library & Kotlinx Coroutines** — Copyright JetBrains s.r.o. and Kotlin Programming Language contributors, licensed under `Apache-2.0`.
- **Moshi** (`com.squareup.moshi:moshi-kotlin`, `moshi-kotlin-codegen`) — Copyright Square, Inc., licensed under `Apache-2.0`.

## Test-Only Libraries (Not Bundled in Release APK)

- **JUnit 4** — `EPL-1.0`
- **Robolectric** — `MIT`
- **AndroidX Test & Kotlinx Coroutines Test** — `Apache-2.0`
