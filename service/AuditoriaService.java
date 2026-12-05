package br.ueg.sgo.service;

import br.ueg.sgo.model.Auditoria;
import br.ueg.sgo.repository.AuditoriaRepository;
import org.springframework.stereotype.Service;

@Service
public class AuditoriaService {

    private final AuditoriaRepository auditorias;

    public AuditoriaService(AuditoriaRepository auditorias) {
        this.auditorias = auditorias;
    }

    public void registrar(String entidade, Long entidadeId, String campo,
                          Object antes, Object depois, Long usuarioId) {
        Auditoria registro = new Auditoria();
        registro.setEntidade(entidade);
        registro.setEntidadeId(entidadeId);
        registro.setCampo(campo);
        registro.setValorAntes(antes == null ? null : antes.toString());
        registro.setValorDepois(depois == null ? null : depois.toString());
        registro.setUsuarioId(usuarioId);
        auditorias.save(registro);
    }
}
