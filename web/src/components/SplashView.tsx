import { Spinner } from './Spinner'
import './splash.css'

/** Site açılırken, oturum belli olana kadar görünür. */
export function SplashView() {
  return (
    <main className="splash">
      <p className="splash-name">SahaBul</p>
      <Spinner size={34} />
    </main>
  )
}
