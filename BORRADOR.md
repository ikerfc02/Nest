# Cuentas Casa – Borrador del proyecto Android

## 1. Objetivo
App móvil para registrar gastos e ingresos del día a día (hogar, ocio, suministros), organizarlos por categorías y ver una **previsión** de los próximos meses.

## 2. MVP (empezar por aquí)
- **Movimientos**: añadir/editar/borrar gasto o ingreso (importe, fecha, categoría, nota, cuenta).
- **Categorías**: Hogar (alquiler/hipoteca, comunidad), Suministros (luz, agua, gas, internet, móvil), Alimentación, Transporte, Ocio, Salud, Otros. Personalizables.
- **Resumen mensual**: total gastado/ingresado, balance, gasto por categoría (gráfico).
- **Gastos recurrentes**: facturas fijas (luz, agua, suscripciones) que se generan solas cada mes/bimestre.
- **Previsión básica**: saldo estimado a fin de mes = saldo actual + ingresos previstos − recurrentes pendientes − media de gasto variable.
- Almacenamiento **local** (sin cuenta ni servidor).

## 3. Fase 2 (después)
- **Presupuestos** por categoría con avisos al acercarse al límite.
- **Varias cuentas** (efectivo, banco, tarjeta) y transferencias entre ellas.
- **Recordatorios** de pagos próximos (notificaciones).
- **Previsión avanzada**: gráfico a 3–12 meses, basada en histórico y estacionalidad (luz/calefacción en invierno).
- **Exportar/importar** CSV y copia de seguridad.
- Etiquetas, adjuntar foto del ticket/factura.
- Gastos compartidos (pareja/familia).

## 4. Ideas a valorar (opcionales)
- Sincronización en la nube (Firebase/Drive), widget de pantalla de inicio, lectura de facturas (OCR), importar extractos bancarios, metas de ahorro.

## 5. Qué NO incluir al principio
Conexión bancaria automática (complejo y regulado), multi-divisa, login/usuarios, publicidad.

## 6. Stack técnico recomendado
- **Kotlin + Jetpack Compose** (Material 3)
- **Room** (SQLite) para datos locales
- **Hilt** para inyección, **ViewModel + StateFlow**, arquitectura MVVM
- **WorkManager** para recurrentes y recordatorios
- **DataStore** para ajustes
- Gráficos: Vico o MPAndroidChart
- Tests: JUnit + Compose UI tests

## 7. Modelo de datos inicial
- `Account(id, name, type, initialBalance)`
- `Category(id, name, icon, color, type[gasto/ingreso])`
- `Transaction(id, amount, date, categoryId, accountId, note, recurringId?)`
- `RecurringRule(id, amount, categoryId, accountId, frequency, nextDate, endDate?)`
- `Budget(id, categoryId, month, limit)`

## 8. Pantallas
1. Inicio (saldo, resumen del mes, previsión)
2. Movimientos (lista + filtros)
3. Añadir/editar movimiento
4. Recurrentes
5. Estadísticas / Previsión
6. Presupuestos
7. Ajustes (categorías, cuentas, exportar)

## 9. Hoja de ruta
1. Crear proyecto, navegación y tema.
2. Room + CRUD de movimientos y categorías.
3. Resumen mensual con gráficos.
4. Recurrentes (WorkManager).
5. Previsión básica.
6. Presupuestos, notificaciones, exportación.
7. Pulido, pruebas y uso real durante 1 mes antes de ampliar.

## 10. Preguntas abiertas
- ¿Uso personal o compartido con pareja/familia?
- ¿Solo local o con copia en la nube?
- ¿Idioma/moneda: solo español/EUR?
- ¿Versión mínima de Android del móvil?
