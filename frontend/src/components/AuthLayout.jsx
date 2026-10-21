import { Link } from 'react-router-dom';
import kitchenRemodelPhoto from '../assets/kitchen-remodel.jpg';
import tradeToolsPhoto from '../assets/trade-tools.jpg';
import './AuthLayout.css';

/**
 * Frame for the login and signup pages: the form on the left, a photo for
 * the role on the right. Customers see a home being worked on; contractors
 * see the tools of the trade. On phones the photo becomes a short banner.
 */

const PHOTOS = {
  // immo RENOVATION on Unsplash (https://unsplash.com/photos/UqNEbyRQ660).
  // Unsplash License: free to use, credit not required.
  customer: {
    src: kitchenRemodelPhoto,
    alt: 'A kitchen being renovated, with counters wrapped in plastic and a step ladder by the cabinets',
  },
  // Louis Hansel on Unsplash (https://unsplash.com/photos/Rf9eElW3Qxo).
  // Unsplash License: free to use, credit not required.
  contractor: {
    src: tradeToolsPhoto,
    alt: 'A hammer, pliers, screwdriver and tape measure on a wooden bench',
  },
};

const ROLES = [
  { role: 'customer', label: 'Customer' },
  { role: 'contractor', label: 'Contractor' },
];

function AuthLayout({ role, mode, title, lede, children, footer }) {
  const photo = PHOTOS[role] || PHOTOS.customer;

  return (
    <main id={`${mode}-page`} className={`auth auth-${role}`}>
      <section className="auth-form-side">
        <div className="auth-form-inner">
          <Link className="auth-brand" to="/">
            <span className="wordmark">TRADE-MON</span>
          </Link>

          <nav className="role-switch" aria-label="Account type">
            {ROLES.map((item) => {
              const current = item.role === role;
              return (
                <Link
                  key={item.role}
                  to={`/${mode}/${item.role}`}
                  className={`role-switch-link${current ? ' is-current' : ''}`}
                  aria-current={current ? 'page' : undefined}
                >
                  {item.label}
                </Link>
              );
            })}
          </nav>

          <header className="auth-head">
            <h1 className="page-title">{title}</h1>
            <p className="lede">{lede}</p>
          </header>

          {children}

          {footer && <div className="auth-footer">{footer}</div>}
        </div>
      </section>

      <figure className="auth-photo">
        <img className="auth-photo-img" src={photo.src} alt={photo.alt} />
      </figure>
    </main>
  );
}

export default AuthLayout;
