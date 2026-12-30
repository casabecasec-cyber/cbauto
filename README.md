# BecasAuto

Las apps de tu celular Android en la pantalla del auto, por Android Auto, sin root.

BecasAuto es una versión modificada (30 de diciembre de 2026) de
[AnyAuto](https://github.com/GitMag/AnyAuto) 0.17, Copyright (C) 2026 GitMag, y se distribuye
bajo la misma licencia, [GPL-3.0](LICENSE), sin garantía.

## Qué cambia frente a AnyAuto

- Menú de inicio propio en la pantalla del auto: a color, por categorías, sin límite de apps.
- Muestra todas las apps desde el primer día, las más usadas primero.
- Modo conducción: en marcha solo quedan mapas y música (velocidad del GPS del celular).
- Portada animada con un auto futurista original, o con una imagen propia.
- En el navegador de una computadora (mismo WiFi, con PIN) y en monitores Miracast o por cable.
- Motor propio: ya no necesita Shizuku ni UnknownAuto en Android 11 o superior. Se empareja con
  el mismo celular, arranca solo tras un reinicio (con WiFi) y se reinstala para Android Auto.
- Se quitó el actualizador.
- Todo en español.

## Instalar

Instala el APK, abre BecasAuto y sigue los pasos que muestra. En Android 10 hace falta además
[Shizuku](https://shizuku.rikka.app/).

## Seguridad

El motor corre con los permisos del usuario shell, los mismos de una computadora conectada por
USB. Solo acepta a esta app y solo se conecta a 127.0.0.1. Deja encendida la depuración USB.

## Código de terceros

- AnyAuto y el método de instalación de UnknownAuto (MIT), Copyright (C) 2026 GitMag.
- [LibADB Android](https://github.com/MuntashirAkon/libadb-android) (GPL-3.0 o Apache-2.0),
  modificada: usa `javax.crypto` en vez de BouncyCastle.
- [jMuxer](https://github.com/samirkumardas/jmuxer) (MIT).
- [SPAKE2-Java](https://github.com/MuntashirAkon/spake2-java) (LGPL-3.0).

Los textos están en `licencias/`.

## Compilar

`./build.sh` (JDK 21, build-tools 35.0.0, android-35). GitHub Actions lo hace en cada cambio de `main`.
