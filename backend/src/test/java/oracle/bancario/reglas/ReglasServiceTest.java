package oracle.bancario.reglas;

import java.math.BigDecimal;
import oracle.admin.model.Usuario;
import oracle.admin.repository.UsuarioRolRepository;
import oracle.bancario.cuentas.model.CuentaBancaria;
import oracle.bancario.transacciones.model.Transaccion;
import oracle.bancario.transacciones.repository.TransaccionRepository;
import oracle.bancario.transacciones.response.TransaccionResponse;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ReglasServiceTest {
    @Mock TransaccionRepository transacciones;
    @Mock UsuarioRolRepository roles;
    @Mock TransaccionRepository.HistorialAprobado historial;

    private final CuentaBancaria origen = cuenta(1L);
    private final CuentaBancaria destino = cuenta(2L);
    private final Transaccion movimiento = new Transaccion();
    private ReglasService motor;

    @BeforeEach
    void preparar() {
        motor = new ReglasService(transacciones, roles);
        origen.setSaldo(new BigDecimal("100.00"));
        movimiento.setTipoTransaccion("PAGO");
        when(roles.tieneRol(1L, "USUARIO")).thenReturn(true);
        when(roles.tieneRol(2L, "USUARIO")).thenReturn(true);
        when(transacciones.historialAprobado(1L, 2L, "PAGO")).thenReturn(historial);
    }

    @ParameterizedTest
    @CsvSource({"10,true,true", "100,false,true", "125,true,false"})
    void primeraOperacionRequiereRevisionYConservaLosControlesDeSaldo(
            BigDecimal monto, boolean pasaVaciado, boolean saldoSuficiente) {
        movimiento.setMonto(monto);
        var resultado = motor.evaluar(movimiento, origen, destino);

        assertThat(resultado.aprobada()).isFalse();
        movimiento.setReglas(resultado.reglas());
        var respuesta = TransaccionResponse.of(movimiento);
        assertThat(respuesta.motivoRevision()).isEqualTo("Primera operación de la cuenta");
        assertThat(respuesta.reglas().subList(0, 3))
                .extracting(TransaccionResponse.ReglaResponse::aprobada)
                .containsExactly(null, null, null);
        assertThat(respuesta.reglas().get(3).aprobada()).isEqualTo(pasaVaciado);
        if (saldoSuficiente) {
            assertThat(respuesta.reglas()).hasSize(4);
        } else {
            var saldo = respuesta.reglas().get(4);
            assertThat(saldo.regla()).isEqualTo("SALDO");
            assertThat(saldo.aprobada()).isFalse();
        }
    }

    @Test
    void conHistorialAprobadoConservaLosUmbralesDeRecurrenciaYMonto() {
        when(historial.getTotal()).thenReturn(5L);
        when(historial.getHaciaDestino()).thenReturn(1L);
        when(historial.getDelTipo()).thenReturn(1L);
        when(historial.getPromedio()).thenReturn(new BigDecimal("20.00"));
        movimiento.setMonto(new BigDecimal("50.00"));

        var enLimite = motor.evaluar(movimiento, origen, destino);
        assertThat(enLimite.aprobada()).isTrue();
        movimiento.setReglas(enLimite.reglas());
        assertThat(TransaccionResponse.of(movimiento).motivoRevision()).isNull();

        movimiento.setMonto(new BigDecimal("50.01"));
        var excedida = motor.evaluar(movimiento, origen, destino);
        assertThat(excedida.aprobada()).isFalse();
        assertThat(excedida.reglas()).extracting(EvaluacionRegla::getAprobada)
                .containsExactly(true, true, false, true);
    }

    private static CuentaBancaria cuenta(long id) {
        var titular = new Usuario();
        titular.setId(id);
        var cuenta = new CuentaBancaria();
        cuenta.setId(id);
        cuenta.setUsuario(titular);
        return cuenta;
    }
}
