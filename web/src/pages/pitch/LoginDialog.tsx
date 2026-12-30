import { Link } from 'react-router'
import { ButtonLink } from '../../components/Button'
import { Dialog } from '../../components/Dialog'
import { paths, withReturnTo } from '../../routing/pages'

/** Girişsiz kişi saat ayırmak isteyince açılır (FR-09). Girişten sonra seçtiği saate döner. */
export function LoginDialog({ returnTo, onClose }: { returnTo: string; onClose: () => void }) {
  return (
    <Dialog title="Giriş yap" onClose={onClose} testId="login-dialog">
      <p className="login-dialog-text">Saati ayırmak için giriş yapmalısın.</p>
      <ButtonLink to={withReturnTo(paths.login, returnTo)} state={{ goBack: true }} data-testid="dialog-login">
        Giriş yap
      </ButtonLink>
      <p className="login-dialog-register">
        Hesabın yok mu?{' '}
        <Link to={withReturnTo(paths.register, returnTo)} state={{ goBack: true }} data-testid="dialog-register">
          Kayıt ol
        </Link>
      </p>
    </Dialog>
  )
}
