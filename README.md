# Nexos Isla

Un náufrago con IA suelto en una isla 2D: tú miras cómo sobrevive.
Tamagotchi inverso: ella se cuida sola (comer, dormir, pescar, talar,
construir, explorar) y tú lees su bitácora.

Todo corre en el teléfono. Sin cuentas.

## Cómo se juega (v2)

Cada segundo real es 1 hora de juego. El cerebro decide una acción por hora.
De noche gasta más energía; con hambre o agotada pierde vida.
Meta: sobrevivir, levantar refugio nv.3 + huerto + fogata y escapar en bote.

- Clima diario: tormentas que encierran, sol que rinde más, luna llena.
- Eventos raros: cofres en la playa, monos ladrones.
- Personalidad: cada náufrago es valiente, precavido o equilibrado.
- Jugar/Pausar, velocidad 1x/2x/4x, nueva isla con semilla aleatoria.
- Mapa con niebla de guerra, ciclo día/noche y bitácora completa.
- Si muere, muestra la causa y los días vividos; si escapa, victoria.
- Autoguardado: cierra y sigue donde ibas. Récords e historial incluidos.
- Segundo plano (Fondo ON): simula con la app cerrada y avisa al morir o
  escapar. Pide permiso de notificaciones solo para eso.

## Cerebro IA local (opcional)

En Ajustes puedes activar planes del LLM cada 6 horas usando tu servidor de
chat-agent en el mismo teléfono (`http://127.0.0.1:8090`, token de
`server/.token`). Si el servidor no responde, el juego sigue con reglas sin
interrumpirse. Por eso la app pide INTERNET, pero solo habla con localhost.

## Estructura

```
├── sim/    Motor puro Kotlin+JVM (isla, reglas, cerebros, guardado). Con pruebas.
├── app/    App Android (Kotlin + Compose): mapa, stats, bitácora, fondo, IA.
└── .github/workflows/  CI: pruebas del sim + APK debug/release.
```

El cerebro es una interfaz (`Brain`): `ScriptedBrain` (reglas por
personalidad) decide siempre; `PlanBrain` lo envuelve y sigue el plan del LLM
cuando hay uno fresco.

## Descargar la APK

Cada push a `main` la compila en Actions: pestaña **Actions** →
último run verde → artifact **nexos-isla-apk** (instala la debug).
Si un build falla, el workflow abre un issue con el extracto del log.

## Stack

AGP 8.5.2 + Kotlin 2.0.20 + Compose BOM 2024.09.00 + Gradle 8.9 + JDK 17
(wrapper incluido, copiado de la plantilla). minSdk 26, targetSdk 34.
