# Nexos Isla

Un náufrago con IA suelto en una isla 2D: tú miras cómo sobrevive.
Tamagotchi inverso: ella se cuida sola (comer, dormir, talar, construir,
explorar) y tú lees su bitácora.

Sin permisos, sin internet, sin cuentas. Todo corre en el teléfono.

## Cómo se juega (v1)

Cada segundo real es 1 hora de juego. La IA decide una acción por hora:
buscar comida, talar madera, comer, dormir, explorar, descansar o mejorar
el refugio. De noche gasta más energía; con hambre o agotada pierde vida.
Si llega a refugio nivel 3 y explora el 100%, va bien.

- Jugar/Pausar, velocidad 1x/2x/4x, nueva isla con semilla aleatoria.
- Mapa con niebla de guerra, ciclo día/noche y bitácora completa.
- Si muere, muestra la causa (inanición o agotamiento) y los días vividos.

## Estructura

```
├── sim/    Motor puro Kotlin+JVM (isla, reglas, cerebro). Con pruebas.
├── app/    App Android (Kotlin + Compose): mapa, stats, bitácora.
└── .github/workflows/  CI: pruebas del sim + APK debug/release.
```

El cerebro es una interfaz (`Brain`): v1 usa reglas programadas
(`ScriptedBrain`); ahí mismo se enchufa el LLM local después.

## Descargar la APK

Cada push a `main` la compila en Actions: pestaña **Actions** →
último run verde → artifact **nexos-isla-apk** (instala la debug).
Si un build falla, el workflow abre un issue con el extracto del log.

## Stack

AGP 8.5.2 + Kotlin 2.0.20 + Compose BOM 2024.09.00 + Gradle 8.9 + JDK 17
(wrapper incluido, copiado de la plantilla). minSdk 26, targetSdk 34.

## Ruta

- v2: cerebro LLM local (tu servidor de chat-agent) para decisiones grandes.
- Tormentas, pesca, más niveles de refugio, estadísticas por partida.
