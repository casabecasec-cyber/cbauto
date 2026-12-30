# BecasAuto

Las apps de tu celular Android en la pantalla del auto, por Android Auto, sin root.

BecasAuto es una versión modificada (30 de diciembre de 2026) de
[AnyAuto](https://github.com/GitMag/AnyAuto) 0.17, Copyright (C) 2026 GitMag, y se distribuye
bajo la misma licencia, [GPL-3.0](LICENSE), sin garantía.

## Qué cambia frente a AnyAuto

- Menú de inicio propio en la pantalla del auto: a color, por categorías, sin límite de apps.
- Muestra todas las apps desde el primer día, las más usadas primero.
- Modo conducción: en marcha solo quedan mapas y música (velocidad del GPS del celular).
- No pide permiso de internet; se quitó el actualizador.
- Todo en español.

## Instalar

1. Instala [Shizuku](https://shizuku.rikka.app/) e inícialo con Depuración inalámbrica (Android 11+).
2. Instala el APK con [UnknownAuto](https://github.com/GitMag/UnknownAuto).
3. Abre BecasAuto y completa los pasos que muestra.

## Compilar

`./build.sh` (JDK 21, build-tools 35.0.0, android-35). GitHub Actions lo hace en cada cambio de `main`.
