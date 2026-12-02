package com.teqmed.maestros.config;

import com.teqmed.maestros.model.Destino;
import com.teqmed.maestros.model.ParametroSistema;
import com.teqmed.maestros.model.Vehiculo;
import com.teqmed.maestros.repository.DestinoRepository;
import com.teqmed.maestros.repository.ParametroSistemaRepository;
import com.teqmed.maestros.repository.VehiculoRepository;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Siembra inicial de catalogos maestros identica a DatosIniciales.kt. */
@Configuration
public class DataSeeder {

    @Bean
    CommandLineRunner sembrarCatalogosMaestros(
            VehiculoRepository vehRepo,
            DestinoRepository destRepo,
            ParametroSistemaRepository paramRepo
    ) {
        return args -> {
            if (vehRepo.count() == 0) {
                vehRepo.save(new Vehiculo("KJTR45", "Toyota", "Hilux 2.4", "EMPRESA", "DIESEL", 12.0, true));
                vehRepo.save(new Vehiculo("BBDD12", "Hyundai", "Accent 1.4", "PARTICULAR", "GASOLINA_95", 14.5, true));
                vehRepo.save(new Vehiculo("LLPP89", "Peugeot", "Partner HDI", "EMPRESA", "DIESEL", 15.0, true));
            }
            if (destRepo.count() == 0) {
                destRepo.save(new Destino("Hospital Guillermo Grant Benavente", "Servicio de Salud Concepción", "HOSPITAL", "Concepción", 5.2, 0, true));
                destRepo.save(new Destino("Centro de Diálisis NefroCare Concepción", "NefroCare Chile S.A.", "DIALISIS", "Concepción", 3.8, 0, true));
                destRepo.save(new Destino("Clínica Biobío", "Empresas Banmédica", "CLINICA", "Talcahuano", 14.5, 0, true));
                destRepo.save(new Destino("Hospital Las Higueras", "Servicio de Salud Talcahuano", "HOSPITAL", "Talcahuano", 18.0, 0, true));
                destRepo.save(new Destino("Hospital Clínico Herminda Martín", "Servicio de Salud Ñuble", "HOSPITAL", "Chillán", 98.0, 0, true));
                destRepo.save(new Destino("Complejo Asistencial Dr. Víctor Ríos Ruiz", "Servicio de Salud Biobío", "HOSPITAL", "Los Ángeles", 125.0, 0, true));
                destRepo.save(new Destino("Hospital Dr. Hernán Henríquez Aravena", "Servicio de Salud Araucanía Sur", "HOSPITAL", "Temuco", 260.0, 0, true));
            }
            // Cada parametro se siembra solo si falta, asi una base existente recibe los precios nuevos.
            // Precios en pesos chilenos por litro (CLP/L), referencia CNE. PRECIO_COMBUSTIBLE_LITRO_CNE
            // es el de gasolina 93 (se mantuvo la clave original para no romper datos existentes).
            sembrarSiFalta(paramRepo, "PRECIO_COMBUSTIBLE_LITRO_CNE", 1240.0, "Comisión Nacional de Energía (CNE / Energía Abierta)");
            sembrarSiFalta(paramRepo, "PRECIO_LITRO_GASOLINA_95", 1290.0, "Comisión Nacional de Energía (CNE / Energía Abierta)");
            sembrarSiFalta(paramRepo, "PRECIO_LITRO_GASOLINA_97", 1340.0, "Comisión Nacional de Energía (CNE / Energía Abierta)");
            sembrarSiFalta(paramRepo, "PRECIO_LITRO_DIESEL", 1010.0, "Comisión Nacional de Energía (CNE / Energía Abierta)");
            sembrarSiFalta(paramRepo, "UMBRAL_DESVIACION_PORCENTAJE", 10.0, "Norma de Auditoría Operacional TEQMED SpA");
            sembrarSiFalta(paramRepo, "UMBRAL_DESVIACION_KM_ABSOLUTO", 5.0, "Norma de Auditoría Operacional TEQMED SpA");
        };
    }

    private static void sembrarSiFalta(ParametroSistemaRepository repo, String tipo, double valor, String fuente) {
        if (repo.findByTipo(tipo).isEmpty()) {
            repo.save(new ParametroSistema(tipo, valor, fuente));
        }
    }
}
