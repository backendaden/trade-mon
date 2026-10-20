import { useNavigate } from 'react-router-dom';

function RolePicker() {
  const navigate = useNavigate();

  return (
    <main className="page">
      <div className="card">
        <div className="page-head">
          <h1>Welcome to <span className="wordmark">TRADE-MON</span></h1>
          <p className="lede">Are you a customer or a contractor?</p>
        </div>

        <div className="actions">
          <button type="button" className="btn btn-primary" onClick={() => navigate('/login/customer')}>
            I'm a customer
          </button>
          <button type="button" className="btn btn-secondary" onClick={() => navigate('/login/contractor')}>
            I'm a contractor
          </button>
        </div>
      </div>
    </main>
  );
}

export default RolePicker;
