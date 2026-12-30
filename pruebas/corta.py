import re,sys
src=open('pruebas/probar.py').read()
# solo: abrir, motor, computadora
for n in ("step('vinculacion real',b)","step('pantalla del auto',d)","step('reconecta tras cerrar la app',e)","step('instalar para el auto',f)","step('instalar, otra via',f2)","step('revive solo',g)"):
    assert n in src,n; src=src.replace(n,'')
i=src.index("    tap('^Apagar$')"); j=src.index("step('computadora y monitor',h)"); src=src[:i]+src[j:]
exec(compile(src,'corta','exec'))
