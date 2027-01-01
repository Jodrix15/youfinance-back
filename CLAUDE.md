# youFinance-back

Spring Boot 4, Java 21, Maven, JPA, MySQL 8, Flyway y JWT. Paquete base: `com.example.finanzas`.

## Comandos (Windows)
- Compilar: `.\mvnw.cmd compile`
- Tests: `.\mvnw.cmd test`. Los de `api/` se saltan sin `TEST_DATASOURCE_URL`; nunca la apuntes a la base real.
- Arrancar: `.\mvnw.cmd spring-boot:run` (puerto 8080, necesita MySQL local con la base `finanzas`)

Compila antes de dar un cambio por hecho.

## Base de datos
- `ddl-auto: validate`: Hibernate no crea nada. Todo cambio de esquema necesita una migración nueva en `src/main/resources/db/migration`, con el número siguiente al último que haya.
- Nunca edites una migración que ya existe.

## Reglas generales
- Las reglas de negocio van en el service, no en el controller ni en el formulario del front.
- Cada usuario solo ve lo suyo: todo service comprueba que el recurso, la cuenta o la categoría pertenece al usuario.

## Gastos recurrentes y suscripciones
- Cada tramo de vida es una fila de `recurrente_periodo` (`fechaInicio`, `fechaFin`). Dar de baja cierra el tramo vigente; reactivar abre otro. Nunca se pisa el anterior, para no perder el historial.
- De eso se encarga `GastoRecurrenteServiceImpl.update`. `isActive` es redundante y lo sincroniza el service.
- `fechaPrimerPago`, `fechaUltimoPago`, `fechaFin` y `fechaProximoPago` se calculan a partir del último tramo: no son columnas de `gasto_recurrente`.
- `recurrente_pago` enlaza un mes con el movimiento que lo paga. No guarda importes: se leen del movimiento. Un mes tiene un solo pago y un movimiento paga un solo mes. Al partir el movimiento, todas las partes siguen enlazadas (`parte`) y lo pagado es su suma.
- Solo enlaza o apunta el usuario. Las sugerencias (`ParecidoPago`) nunca enlazan solas y no se crean movimientos por fecha.
- Un mes sin enlazar no es un impago: no se sabe.
- El movimiento tiene que ser un gasto del mismo mes, del anterior o del siguiente. Si al editarlo deja de serlo, se suelta el enlace. Al borrarlo, lo borra la base de datos.
- Lo que cuenta cada mes: lo pagado, si está enlazado. Si no, en los fijos el precio en vigor el día de cobro y en los variables lo apuntado para ese mes; sin apunte, 0.

## Cuentas, saldos y transferencias
- El saldo no se guarda: es `saldo_inicial` más la suma de los movimientos.
- Una transferencia son dos apuntes con el mismo `transferencia_id`, uno negativo y otro positivo. Se crean, editan y borran juntos. No es ingreso ni gasto.
- Al leer un CSV no se guarda nada. Si la otra mitad de una línea ya está apuntada en otra cuenta como gasto o ingreso (mismo importe, signo contrario, a 3 días como mucho), se propone (`TransferenciasAlImportar`): nunca se unen solas. Al confirmarla, ese gasto o ingreso se borra y se crea la transferencia. No se ofrecen los que pagan un recurrente, salen de una hucha o son de una posición. Las que están en dos archivos sin importar las empareja el front.
- `POST /api/importacion` guarda varias cuentas y crea las huchas que falten en una sola transacción: o entra todo o no entra nada.
- `transferencia_recordada` (V22): texto y cuenta del extracto → la otra cuenta. Solo si el usuario marca «Recordar».
- El patrimonio neto resta la deuda pendiente, no el total con intereses.

## Cuentas de inversión
- Están en la misma tabla `cuenta`, con `tipo` = `CORRIENTE` o `INVERSION`.
- Modelo de efectivo más posiciones: lo transferido queda como efectivo y aportar a una posición lo descuenta.
- Meter o sacar dinero es una transferencia con una cuenta corriente.
- Solo admiten ingresos y transferencias, no gastos nuevos. Sus categorías de ingreso son de la familia Inversión.

## Posiciones (V18)
- Con `cantidad`, el valor es siempre cantidad × precio y no se escribe. Sin ella, se escribe a mano. `no_cotiza` = es a mano a propósito; sin cantidad ni `no_cotiza`, falta completarla.
- El precio se escribe a mano o, con `precio_automatico` (V21), es el último cierre de su ISIN (`PreciosAutomaticos`, al abrir Inversiones). Solo para el usuario de `PRECIOS_USUARIO` y con `EODHD_API_KEY`: el plan de EODHD es personal y prohíbe enseñar sus datos a otros, así que no lo abras a más usuarios. 20 consultas al día, una por ISIN, entre todos los entornos.
- Solo cambian solas las posiciones con «Precio automático». Escribir un precio las pasa a mano; comprar o vender, no, y siguen valiendo el último cierre. No se convierte de otra divisa ni se aplica un cierre de más del doble o menos de la mitad del que había.
- Todo cambio de precio pasa por `HistorialPrecios`, que guarda el del día en `inversion_precio`.
- La variación de un periodo sale de los precios, no del dinero metido. Sin dos precios de días distintos es null («no se sabe»), nunca 0.
- Comprar, vender, aportar o retirar guarda una fila en `inversion_operacion`, que sigue aunque la posición se venda o se borre: por eso `inversion_id` no es clave foránea. No hay filas de antes de la V18 ni se inventan.
- Comisión e impuestos suben el aportado al comprar y bajan lo cobrado al vender. `importe` va siempre sin ellos. Ganancia realizada = importe − comisión − impuestos − `aportado_baja`.
- Vender todo borra la posición. Una posición con cantidad solo se reparte entre cuentas, no en otros activos.
- `transaccion.inversion_id` dice de qué posición es un dividendo o interés. Es opcional; al editar, null = no cambia y 0 = se quita.

## Huchas (V19)
- Una hucha es parte del saldo de UNA cuenta corriente. No cambia el saldo, el patrimonio, los ingresos ni los gastos. Libre = saldo − lo que hay en sus huchas; si sale negativo se avisa, no se corrige solo.
- Lo que hay en una hucha no se guarda: es la suma de `hucha_movimiento` más los gastos con su `transaccion.hucha_id`. Todo pasa por `FondosHuchas`.
- `hucha_movimiento` no es un movimiento de la cuenta: no sale en Movimientos ni en ningún total. Entre dos huchas son dos filas con el mismo `traspaso_id`, que se borran juntas.
- Un gasto pagado con una hucha es un gasto normal que baja la hucha y no lo libre. Al cambiarlo de cuenta deja de ser de ella. Al borrar la hucha, el gasto sigue.
- Al importar, una línea con `huchaId` mueve dinero dentro de la cuenta: con cargo entra en la hucha y con abono sale. El front propone la hucha por su nombre; aquí no se adivina nada.
- `toda_la_cuenta` = la hucha es el saldo entero; esa cuenta no puede tener otras ni se asigna a mano.
- El estado (adelantada, en riesgo…) compara lo que el usuario piensa apartar con lo que hace falta. No aparta nada solo ni es una previsión.
- Una cuenta con huchas activas no se cierra, no se borra ni cambia de tipo.
- `en_presupuesto` se guarda y se suma en «Este mes», pero Presupuestos todavía no lo usa.

## Me deben (V23)
- `prestamo` es dinero del usuario que tiene otra persona. Puede colgar del gasto con el que salió (varios por gasto, sin pasar de su importe) o de ninguno. `prestamo_cobro` enlaza cada devolución con su ingreso; el importe es el del movimiento.
- El saldo y el patrimonio no cambian: el dinero ya salió. Lo que le deben no suma en el patrimonio.
- Gastos, ingresos, presupuestos y recurrentes suman `TransaccionEntity.propio`, no `importe`: sin lo que deben otros, y 0 en una devolución. Los saldos, huchas y cuentas de inversión usan `importe`. Una consulta nueva de gastos o ingresos usa `propio`.
- Dado por perdido, lo que faltaba vuelve a ser gasto en la fecha del movimiento.
- Los movimientos creados desde Me deben van sin categoría (`apuntarSinCategoria`). Solo entonces se puede editar un gasto o ingreso sin ella.
- Un movimiento enlazado no se parte, no cambia de tipo ni baja de lo que le deben (`EnlacesPrestamos`). Borrar el gasto deja el préstamo sin enlazar; borrar el ingreso deshace la devolución.

## Trofeos (V24)
- `CalculoTrofeos` recorre el historial mes a mes y da siempre lo mismo con los mismos datos; `DatosDeTrofeos` lo reúne. Nada va por euros, para que cueste igual con cualquier sueldo. Los textos están en el front.
- Solo cuentan los meses terminados. La fecha es la de cuando pasó, no la de cuando se abrió la app.
- Los vivos (`Trofeo.vivo`) tienen un mes de margen: el primero por debajo es «en riesgo» y el segundo seguido, «en pausa», que no suma puntos. Vuelven solos. El resto es para siempre, aunque se borren los datos.
- El rango sube en cuanto hay puntos y baja como mucho un nivel por mes terminado. Nadie empieza por debajo del que tenía con los logros (`rango_usuario.inicial`).
- El colchón es el dinero de las cuentas corrientes, con sus huchas, entre el gasto medio. Lo invertido no cuenta. Se usa `propio` para gastos e ingresos.
- `trofeo_usuario.visto` y `rango_usuario.visto` dicen de qué se ha avisado ya. De una bajada nunca se avisa.
- No cambies el código de un trofeo: con él se sabe que el usuario ya lo tiene. `logro_usuario` es de la versión anterior y solo se lee.

## Rendimiento, divisa, zona y sector (V20)
- `RendimientoInversiones` lo calcula día a día: lo ganado es lo que cambia `inversion_valor`, menos lo que entra o sale (`inversion_flujo`), más dividendos e intereses, menos comisiones e impuestos. El efectivo no cuenta.
- Todo lo que cambie el valor de una posición sin ser ganancia guarda su `inversion_flujo`: las compras y ventas, solas, con `HistorialInversiones.registrarOperacion`; altas, bajas, cambios de cuenta y correcciones de cantidad, con `apuntarEntrada` o `apuntarCambio`. Si falta, sale una ganancia falsa.
- `users.rendimiento_desde`: de antes de ese día no se sabe y no se calcula. Null = se sabe todo.
- Dos rentabilidades: la de las inversiones (TWR, no influye cuándo se aporta) y la del dinero (TIR). Al año, solo con un año o más de datos.
- Divisa, zonas y sectores los escribe el usuario. No llegan a 100 = el resto está sin indicar. Se admite hasta 105, porque las fichas redondean: se guarda lo escrito y el front lo reparte sobre 100. La divisa no convierte importes.

## Patrimonio pasado (sección Cuentas)
- Lo calcula `PatrimonioServiceImpl`. Un valor que no se sabe es null, nunca 0.
- Dinero en cuentas: el saldo de hoy menos lo que se movió después. No se guarda.
- Posiciones: `inversion_valor`, por cuenta. Todo lo que cambie el valor de una posición llama a `HistorialInversiones.registrarHoy`; si el movimiento tiene fecha pasada, también a `desplazar`.
- Deudas: `deuda_cambio` guarda cada pago con su fecha y cada corrección a mano.
- `patrimonio_snapshot` solo se usa para los días anteriores a ese historial (V15).
- Una cuenta oculta sigue sumando; una excluida, no, tampoco en el dashboard. Una cerrada está a 0 y no admite movimientos ni posiciones.

## Seguridad
- El registro pide un código de invitación (`AUTH_REGISTER_INVITATION_CODE`); sin código configurado está cerrado. Si se registra alguien ajeno a la familia, Jordi pasa a ser responsable de sus datos (RGPD).
- El JWT viaja en una cookie httpOnly, con protección CSRF y límite de intentos en el login.
- Los secretos de UAT y PRO están en Render. Nunca los escribas en el repo.

## Otros documentos
- `docs/seguridad.md`: cómo funciona la seguridad. Si la cambias, actualízalo.
- `docs/apuntes_spring_controllers.html` es material de aprendizaje, no especificación.
