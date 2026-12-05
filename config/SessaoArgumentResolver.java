package br.ueg.sgo.config;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.core.MethodParameter;
import org.springframework.stereotype.Component;
import org.springframework.web.bind.support.WebDataBinderFactory;
import org.springframework.web.context.request.NativeWebRequest;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.method.support.ModelAndViewContainer;

@Component
public class SessaoArgumentResolver implements HandlerMethodArgumentResolver {

    @Override
    public boolean supportsParameter(MethodParameter parametro) {
        return Sessao.class.equals(parametro.getParameterType());
    }

    @Override
    public Object resolveArgument(MethodParameter parametro, ModelAndViewContainer mav,
                                  NativeWebRequest requisicao, WebDataBinderFactory binder) {
        HttpServletRequest http = requisicao.getNativeRequest(HttpServletRequest.class);
        return http == null ? null : http.getAttribute(SessaoFiltro.ATRIBUTO);
    }
}
