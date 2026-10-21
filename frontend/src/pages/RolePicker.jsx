import { Link } from 'react-router-dom';
import './RolePicker.css';

// Same list the server accepts (ProjectRequestService.TRADES).
const TRADES = ['General Carpentry', 'Electrical', 'Plumbing', 'HVAC', 'Tiling/Flooring'];

const ROLES = [
  {
    role: 'customer',
    title: "I'm a customer",
    summary: 'I need work done on my home.',
    buttonClass: 'btn-primary',
  },
  {
    role: 'contractor',
    title: "I'm a contractor",
    summary: 'I do the work.',
    buttonClass: 'btn-secondary',
  },
];

function RolePicker() {
  return (
    <main id="role-picker" className="landing">
      <section className="landing-intro">
        <div className="landing-intro-inner">
          <h1 className="page-title landing-title">Welcome to <span className="wordmark">TRADE-MON</span></h1>
          <p className="landing-lede">
            Hire a local contractor for work on your home, or find your next job if you are in the trades.
          </p>

          <div className="trades">
            <h2 className="section-label">Trades on TRADE-MON</h2>
            <ul className="trade-list">
              {TRADES.map((trade) => (
                <li key={trade} className="trade-item">{trade}</li>
              ))}
            </ul>
          </div>
        </div>
      </section>

      <section className="landing-choose" aria-labelledby="choose-title">
        <div className="landing-choose-inner">
          <h2 id="choose-title" className="choose-title">Are you a customer or a contractor?</h2>

          <div className="role-grid">
            {ROLES.map((item) => (
              <article key={item.role} id={`role-${item.role}`} className="card role-card">
                <div className="role-card-head">
                  <h3 className="role-card-title">{item.title}</h3>
                  <p className="muted">{item.summary}</p>
                </div>

                <Link className={`btn ${item.buttonClass} btn-full`} to={`/login/${item.role}`}>
                  Log in as a {item.role}
                </Link>
                <p className="muted role-signup">
                  New here? <Link to={`/signup/${item.role}`}>Create a {item.role} account</Link>
                </p>
              </article>
            ))}
          </div>
        </div>
      </section>
    </main>
  );
}

export default RolePicker;
