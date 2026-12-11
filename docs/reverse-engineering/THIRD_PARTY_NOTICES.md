# Third-party notices — Native Reverse Engineering

## Capstone disassembly framework 5.0.9

Copyright (c) 2013, COSEINC. All rights reserved.

Redistribution and use in source and binary forms, with or without
modification, are permitted provided that the following conditions are met:

* Redistributions of source code must retain the above copyright notice, this
  list of conditions and the following disclaimer.
* Redistributions in binary form must reproduce the above copyright notice,
  this list of conditions and the following disclaimer in the documentation
  and/or other materials provided with the distribution.
* Neither the name of the developer(s) nor the names of its contributors may be
  used to endorse or promote products derived from this software without
  specific prior written permission.

THIS SOFTWARE IS PROVIDED BY THE COPYRIGHT HOLDERS AND CONTRIBUTORS "AS IS" AND
ANY EXPRESS OR IMPLIED WARRANTIES, INCLUDING, BUT NOT LIMITED TO, THE IMPLIED
WARRANTIES OF MERCHANTABILITY AND FITNESS FOR A PARTICULAR PURPOSE ARE
DISCLAIMED. IN NO EVENT SHALL THE COPYRIGHT HOLDER OR CONTRIBUTORS BE LIABLE FOR
ANY DIRECT, INDIRECT, INCIDENTAL, SPECIAL, EXEMPLARY, OR CONSEQUENTIAL DAMAGES
(INCLUDING, BUT NOT LIMITED TO, PROCUREMENT OF SUBSTITUTE GOODS OR SERVICES;
LOSS OF USE, DATA, OR PROFITS; OR BUSINESS INTERRUPTION) HOWEVER CAUSED AND ON
ANY THEORY OF LIABILITY, WHETHER IN CONTRACT, STRICT LIABILITY, OR TORT
(INCLUDING NEGLIGENCE OR OTHERWISE) ARISING IN ANY WAY OUT OF THE USE OF THIS
SOFTWARE, EVEN IF ADVISED OF THE POSSIBILITY OF SUCH DAMAGE.

Full text: `app/src/main/cpp/capstone/LICENSE.TXT` and
`app/src/main/assets/licenses/capstone-5.0.9.txt`.

Project: https://www.capstone-engine.org

## Ghidra decompiler 11.3.2

Ghidra is developed by the National Security Agency and licensed under the
Apache License, Version 2.0.

- Project: https://github.com/NationalSecurityAgency/ghidra
- Copyright: National Security Agency and contributors.
- Used portion: decompiler C++ core and the AArch64 SLEIGH language
  definition, compiled into `libmp_ghidra.so` for `arm64-v8a` and `x86_64`.
- Full license text: `app/src/main/assets/licenses/Ghidra.txt` and the
  repository copy `app/src/main/assets/licenses/Apache-2.0.txt`.
- Language assets: `app/src/main/assets/ghidra/AARCH64.{ldefs,pspec,cspec,sla}`.

## AndroidX, Material Components

Apache License 2.0. See the repository's existing notices and
`app/src/main/assets/licenses/Apache-2.0.txt`.

## SQLCipher for Android

`net.zetetic:sqlcipher-android:4.21.0`, Zetetic LLC. Java API classes are
packaged in the APK; the native library is provisioned at runtime by the
database module. See the SQLCipher license distributed with the artifact.
