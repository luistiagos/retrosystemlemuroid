"""Loja falsa para o e2e do login: imita as rotas /api/app do backend, sem tocar a produção.

    python loja_falsa.py [porta]        (padrão 8787; no emulador é http://10.0.2.2:<porta>)

Build de teste: -PcontaObrigatoria=true -PcontaApiUrl=http://10.0.2.2:8787

O e-mail escolhe a resposta do login: ok@, inativa@, primeiro@, limite@, fora@; qualquer outro, ou
senha diferente de "senha123", devolve 401. Controles, de qualquer navegador ou curl:
    GET /controle/aprovar     o próximo poll do QR entrega o token
    GET /controle/expirar     o próximo poll do QR devolve 410
    GET /controle/revogar     account/session passa a devolver 410
    GET /controle/status/<n>  account/session passa a devolver <n> (200 volta ao normal)
"""
import json
import sys
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

AREA = 'https://digitalmemberarea.digitalstoregames.com/ativar'
estado = {'aprovado': False, 'expirado': False, 'sessao': 200, 'codigos': 0}
ERROS_DO_LOGIN = {
    'inativa': (403, {'error': 'conta_inativa'}),
    'primeiro': (409, {'error': 'primeiro_acesso', 'url': 'https://example.com/criar-senha?t=abc123'}),
    'limite': (429, {'error': 'muitas_tentativas'}),
    'fora': (503, {'error': 'indisponivel'}),
}


def responder(rota, corpo):
    if rota == '/api/app/account/login':
        quem = corpo.get('email', '').split('@')[0].lower()
        if quem in ERROS_DO_LOGIN:
            return ERROS_DO_LOGIN[quem]
        if quem == 'ok' and corpo.get('password') == 'senha123':
            return 200, {'snapshot': 'a.b.c', 'device_token': 'tok-senha'}
        return 401, {'error': 'senha_invalida'}
    if rota == '/api/app/account/forgot-password':
        return 200, {'ok': True}
    if rota == '/api/app/account/session':
        if estado['sessao'] == 200:
            return 200, {'snapshot': 'a.b.c'}
        return estado['sessao'], {'error': 'revogado' if estado['sessao'] == 410 else 'outro'}
    if rota == '/api/app/device/start':
        estado['codigos'] += 1
        codigo = 'K7QX-M2P%d' % (estado['codigos'] % 10)
        return 200, {'device_code': 'dc-%d' % estado['codigos'], 'user_code': codigo,
                     'verification_uri': AREA, 'verification_uri_complete': f'{AREA}?code={codigo}',
                     'expires_in': 600, 'interval': 5}
    if rota == '/api/app/device/poll':
        if estado['expirado']:
            estado['expirado'] = False
            return 410, {'error': 'expirado'}
        if estado['aprovado']:
            estado['aprovado'] = False
            return 200, {'snapshot': 'a.b.c', 'device_token': 'tok-qr'}
        return 428, {'error': 'pendente'}
    if rota == '/api/app/logout':
        return 200, {'ok': True}
    return 404, {'error': 'rota'}


class Loja(BaseHTTPRequestHandler):
    def enviar(self, status, obj):
        dados = json.dumps(obj).encode()
        self.send_response(status)
        self.send_header('Content-Type', 'application/json')
        self.send_header('Content-Length', str(len(dados)))
        self.end_headers()
        self.wfile.write(dados)

    def do_POST(self):
        corpo = json.loads(self.rfile.read(int(self.headers.get('Content-Length') or 0)) or b'{}')
        status, resposta = responder(self.path, corpo)
        corpo.pop('password', None)
        print(self.path, status, self.headers.get('Authorization'), json.dumps(corpo), flush=True)
        self.enviar(status, resposta)

    def do_GET(self):
        partes = self.path.strip('/').split('/')
        if partes[:1] != ['controle'] or len(partes) < 2:
            return self.enviar(404, {})
        if partes[1] == 'aprovar':
            estado['aprovado'] = True
        elif partes[1] == 'expirar':
            estado['expirado'] = True
        elif partes[1] == 'revogar':
            estado['sessao'] = 410
        elif partes[1] == 'status':
            estado['sessao'] = int(partes[2])
        print('CONTROLE', self.path, flush=True)
        self.enviar(200, estado)

    def log_message(self, *args):
        pass


if __name__ == '__main__':
    porta = int(sys.argv[1]) if len(sys.argv) > 1 else 8787
    print('loja falsa em', porta, flush=True)
    ThreadingHTTPServer(('127.0.0.1', porta), Loja).serve_forever()
