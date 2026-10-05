import { useNavigate } from 'react-router-dom';

function RolePicker() {
  const navigate = useNavigate();

  return (
    <div style={{ textAlign: 'center', marginTop: '100px' }}>
      <h1>Trade-Mon</h1>
      <p>Are you a customer or a contractor?</p>

      <div style={{ marginTop: '30px' }}>
        <button
          onClick={() => navigate('/login/customer')}
          style={{ margin: '10px', padding: '15px 30px', fontSize: '16px' }}
        >
          I'm a Customer
        </button>

        <button
          onClick={() => navigate('/login/contractor')}
          style={{ margin: '10px', padding: '15px 30px', fontSize: '16px' }}
        >
          I'm a Contractor
        </button>
      </div>
    </div>
  );
}

export default RolePicker;