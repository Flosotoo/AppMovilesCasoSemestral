package com.teqmed.usuarios.config;

import com.teqmed.usuarios.model.Rol;
import com.teqmed.usuarios.model.Usuario;
import com.teqmed.usuarios.repository.RolRepository;
import com.teqmed.usuarios.repository.UsuarioRepository;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Siembra inicial simetrica con DatosIniciales.kt de Android. */
@Configuration
public class DataSeeder {

    @Bean
    CommandLineRunner sembrarDatosUsuarios(RolRepository rolRepo, UsuarioRepository usuarioRepo) {
        return args -> {
            if (rolRepo.count() == 0) {
                Rol admin = rolRepo.save(new Rol("ADMIN", "Administrador del Sistema"));
                Rol jefe = rolRepo.save(new Rol("JEFE", "Jefe de Servicio"));
                Rol tecnico = rolRepo.save(new Rol("TECNICO", "Técnico en Terreno"));
                Rol gerencia = rolRepo.save(new Rol("GERENCIA", "Gerencia y Finanzas"));

                if (usuarioRepo.count() == 0) {
                    usuarioRepo.save(new Usuario("11111111-1", "Administrador TEQMED", "admin@teqmed.cl", "admin123", admin.getId(), true, false, true));
                    usuarioRepo.save(new Usuario("22222222-2", "Carlos Muñoz (Jefe Servicio)", "jefe@teqmed.cl", "jefe123", jefe.getId(), true, false, true));
                    usuarioRepo.save(new Usuario("33333333-3", "Juan Perez (Tecnico Terreno)", "tecnico@teqmed.cl", "tecnico123", tecnico.getId(), true, false, true));
                    usuarioRepo.save(new Usuario("44444444-4", "Sofia Valenzuela (Gerencia)", "gerencia@teqmed.cl", "gerencia123", gerencia.getId(), true, false, true));
                }
            }
        };
    }
}
